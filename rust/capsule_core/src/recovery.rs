use crate::lifecycle::LifecycleState;
use crate::media::{MediaEngineState, PlaybackStatus};
use crate::queue::EventQueue;
use crate::state::{CapsuleDomainState, CapsuleMode};

#[derive(Debug, Default, Clone)]
pub struct RecoveryManager {
    pub recovery_count: u64,
    pub last_recovery_ms: u64,
}

impl RecoveryManager {
    /// Performs safe consistency repair after service restart or anomalous transitions:
    /// - Ensures dismissed mode isn't stuck if no renderable activities exist anymore.
    /// - Ensures media isn't stuck in Playing with an empty track title.
    /// - Ensures transient alerts with stale timestamps (> 60s old) are purged cleanly.
    /// - Clears stale dedup cache on service restart so fresh system re-syncs aren't swallowed.
    pub fn recover_on_restart(
        &mut self,
        domain: &mut CapsuleDomainState,
        media: &mut MediaEngineState,
        queue: &mut EventQueue,
        lifecycle: &LifecycleState,
        now_ms: u64,
    ) -> bool {
        let mut repaired = false;
        queue.reset_dedup_cache();

        if media.status != PlaybackStatus::Stopped && media.title.trim().is_empty() {
            media.clear_session(now_ms);
            repaired = true;
        }

        // Purge any orphaned transient alerts that missed their expiry while service was suspended
        if domain.expire_transients(now_ms) {
            repaired = true;
        }

        if domain.mode == CapsuleMode::DismissedToNotification && !media.has_active_track() && !domain.call.is_active {
            domain.mode = CapsuleMode::Hidden;
            repaired = true;
        }

        if domain.mode == CapsuleMode::Expanded && !lifecycle.is_screen_on {
            domain.mode = CapsuleMode::Mini;
            domain.auto_collapse_deadline_ms = 0;
            repaired = true;
        }

        self.recovery_count = self.recovery_count.saturating_add(1);
        self.last_recovery_ms = now_ms;
        repaired
    }

    pub fn sanitize_periodic(
        &mut self,
        domain: &mut CapsuleDomainState,
        media: &mut MediaEngineState,
        now_ms: u64,
    ) -> bool {
        let mut repaired = false;
        if media.status != PlaybackStatus::Stopped && media.title.trim().is_empty() {
            media.clear_session(now_ms);
            repaired = true;
        }
        // Guard against stuck morph state (> 4 seconds)
        if domain.morph_active && domain.morph_expires_at_ms == 0 {
            domain.morph_active = false;
            repaired = true;
        }
        if repaired {
            self.recovery_count = self.recovery_count.saturating_add(1);
            self.last_recovery_ms = now_ms;
        }
        repaired
    }
}
