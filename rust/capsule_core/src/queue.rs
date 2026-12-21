use std::cmp::Ordering;
use std::collections::{BinaryHeap, HashMap, VecDeque};

use crate::events::{EngineEvent, EventDomain, EventType};

#[derive(Debug, Clone)]
struct QueuedItem {
    order: u64,
    event: EngineEvent,
}

impl PartialEq for QueuedItem {
    fn eq(&self, other: &Self) -> bool {
        self.event.priority == other.event.priority && self.order == other.order
    }
}

impl Eq for QueuedItem {}

impl PartialOrd for QueuedItem {
    fn partial_cmp(&self, other: &Self) -> Option<Ordering> {
        Some(self.cmp(other))
    }
}

impl Ord for QueuedItem {
    fn cmp(&self, other: &Self) -> Ordering {
        self.event
            .priority
            .cmp(&other.event.priority)
            .then_with(|| other.order.cmp(&self.order))
    }
}

#[derive(Debug, Clone, Copy)]
struct DedupRecord {
    fingerprint: u64,
    timestamp_ms: u64,
}

#[derive(Debug, Default)]
pub struct EventQueue {
    heap: BinaryHeap<QueuedItem>,
    next_order: u64,
    max_capacity: usize,
    recent_dedups: VecDeque<DedupRecord>,
    domain_generations: HashMap<EventDomain, u64>,
    domain_last_ts: HashMap<EventDomain, (u64, u64)>, // (timestamp_ms, source_seq)
    pub total_enqueued: u64,
    pub deduplicated_count: u64,
    pub out_of_order_dropped: u64,
    pub cancelled_count: u64,
}

impl EventQueue {
    pub fn new(max_capacity: usize) -> Self {
        Self {
            heap: BinaryHeap::with_capacity(64),
            next_order: 1,
            max_capacity: max_capacity.max(32),
            recent_dedups: VecDeque::with_capacity(128),
            domain_generations: HashMap::new(),
            domain_last_ts: HashMap::new(),
            total_enqueued: 0,
            deduplicated_count: 0,
            out_of_order_dropped: 0,
            cancelled_count: 0,
        }
    }

    pub fn current_generation(&self, domain: EventDomain) -> u64 {
        *self.domain_generations.get(&domain).unwrap_or(&0)
    }

    pub fn cancel_domain(&mut self, domain: EventDomain) -> u64 {
        let next_gen = self.current_generation(domain).saturating_add(1);
        self.domain_generations.insert(domain, next_gen);
        // Count how many queued items will be cancelled on drain
        let stale = self
            .heap
            .iter()
            .filter(|q| q.event.event_type.domain() == domain && q.event.generation < next_gen)
            .count() as u64;
        self.cancelled_count = self.cancelled_count.saturating_add(stale);
        next_gen
    }

    /// Enqueues an event after running deduplication, out-of-order checks, and cancellation rules.
    /// Returns `true` if accepted into queue.
    pub fn enqueue(&mut self, mut event: EngineEvent) -> bool {
        let domain = event.event_type.domain();
        let now_ts = event.timestamp_ms;

        // 1. Out-of-order protection:
        // If an event brings an explicit non-zero source_seq AND timestamp_ms strictly older than
        // the latest accepted event for that domain, reject stale arrivals safely.
        // Exception: Critical lifecycle/call endings are never silently dropped unless timestamp is strictly older and seq is strictly lower.
        if event.source_seq > 0 {
            if let Some(&(last_ts, last_seq)) = self.domain_last_ts.get(&domain) {
                if event.timestamp_ms + 50 < last_ts && event.source_seq < last_seq {
                    self.out_of_order_dropped += 1;
                    return false;
                }
                if event.timestamp_ms == last_ts && event.source_seq <= last_seq && event.event_type != EventType::ServiceRestarted {
                    self.out_of_order_dropped += 1;
                    return false;
                }
            }
        }

        // 2. Deduplication window check
        let fp = event.dedup_fingerprint();
        let window_ms = event.event_type.dedup_window_ms();
        self.prune_dedups(now_ts);
        if window_ms > 0
            && self
                .recent_dedups
                .iter()
                .any(|r| r.fingerprint == fp && now_ts.saturating_sub(r.timestamp_ms) <= window_ms)
        {
            self.deduplicated_count += 1;
            return false;
        }

        // 3. Cancellation of older superseded events in the same domain
        match event.event_type {
            EventType::CallEnded
            | EventType::MusicStopped
            | EventType::TrackChanged
            | EventType::TimerCleared
            | EventType::FlashlightDisabled
            | EventType::FlashlightEnabled
            | EventType::CapsuleDismissed
            | EventType::CapsuleExpanded
            | EventType::CapsuleCollapsed
            | EventType::MorphCleared => {
                self.cancel_domain(domain);
            }
            _ => {}
        }

        let active_gen = self.current_generation(domain);
        event.generation = active_gen;

        // Update domain monotonic watermark
        if event.source_seq > 0 {
            let entry = self.domain_last_ts.entry(domain).or_insert((0, 0));
            if event.timestamp_ms > entry.0 || event.source_seq > entry.1 {
                *entry = (event.timestamp_ms.max(entry.0), event.source_seq.max(entry.1));
            }
        }

        // Record dedup entry
        if self.recent_dedups.len() >= 128 {
            self.recent_dedups.pop_front();
        }
        self.recent_dedups.push_back(DedupRecord {
            fingerprint: fp,
            timestamp_ms: now_ts,
        });

        // Bounded capacity guard: drop lowest-priority items if full
        if self.heap.len() >= self.max_capacity {
            self.evict_low_priority();
        }

        let order = self.next_order;
        self.next_order = self.next_order.saturating_add(1);
        self.total_enqueued += 1;
        self.heap.push(QueuedItem { order, event });
        true
    }

    pub fn pop_next_valid(&mut self) -> Option<EngineEvent> {
        while let Some(item) = self.heap.pop() {
            let domain = item.event.event_type.domain();
            let cur_gen = self.current_generation(domain);
            if item.event.generation < cur_gen {
                continue;
            }
            return Some(item.event);
        }
        None
    }

    pub fn len(&self) -> usize {
        self.heap.len()
    }

    fn prune_dedups(&mut self, now_ts: u64) {
        while let Some(front) = self.recent_dedups.front() {
            if now_ts.saturating_sub(front.timestamp_ms) > 1000 {
                self.recent_dedups.pop_front();
            } else {
                break;
            }
        }
    }

    fn evict_low_priority(&mut self) {
        let mut items: Vec<QueuedItem> = self.heap.drain().collect();
        items.sort_by(|a, b| b.cmp(a));
        let keep = (self.max_capacity * 3) / 4;
        items.truncate(keep);
        for item in items {
            self.heap.push(item);
        }
    }

    pub fn reset_dedup_cache(&mut self) {
        self.recent_dedups.clear();
    }
}
