pub mod animation;
pub mod events;
pub mod jni_bridge;
pub mod lifecycle;
pub mod media;
pub mod protocol;
pub mod queue;
pub mod recovery;
pub mod state;

use animation::AnimationEngineState;
use events::{EngineEvent, EventDomain, EventType};
use lifecycle::{LifecycleState, ServiceCoordinator};
use media::{MediaEngineState, PlaybackStatus};
use protocol::{encode_diagnostics, encode_snapshot, DIAGNOSTICS_ARRAY_LEN, SNAPSHOT_ARRAY_LEN};
use queue::EventQueue;
use recovery::RecoveryManager;
use state::{ActiveCard, CallPhase, CapsuleDomainState, CapsuleMode, EngineConfig};

#[derive(Debug)]
pub struct CapsuleEngine {
    pub config: EngineConfig,
    pub domain: CapsuleDomainState,
    pub media: MediaEngineState,
    pub queue: EventQueue,
    pub lifecycle: LifecycleState,
    pub recovery: RecoveryManager,
    pub anim: AnimationEngineState,
    pub state_version: u64,
    last_emitted_hash: u64,
    last_now_ms: u64,
}

impl Default for CapsuleEngine {
    fn default() -> Self {
        Self::new()
    }
}

impl CapsuleEngine {
    pub fn new() -> Self {
        let config = EngineConfig::default();
        let domain = CapsuleDomainState::default();
        let media = MediaEngineState::default();
        let lifecycle = LifecycleState::default();
        let anim = AnimationEngineState::compute(&domain, &media, &config, true, false);
        let mut engine = Self {
            config,
            domain,
            media,
            queue: EventQueue::new(256),
            lifecycle,
            recovery: RecoveryManager::default(),
            anim,
            state_version: 1,
            last_emitted_hash: 0,
            last_now_ms: 0,
        };
        engine.last_emitted_hash = engine.compute_snapshot_hash(0);
        engine
    }

    pub fn dispatch_event(&mut self, event: EngineEvent) -> Option<[i64; SNAPSHOT_ARRAY_LEN]> {
        let now_ms = event.timestamp_ms.max(self.last_now_ms);
        self.last_now_ms = now_ms;

        if !self.queue.enqueue(event) {
            return None;
        }

        while let Some(ev) = self.queue.pop_next_valid() {
            self.apply_event(ev);
        }

        self.finalize_step(now_ms)
    }

    pub fn update_config(
        &mut self,
        cfg: EngineConfig,
        now_ms: u64,
    ) -> Option<[i64; SNAPSHOT_ARRAY_LEN]> {
        let ts = now_ms.max(self.last_now_ms);
        self.last_now_ms = ts;
        self.config = cfg;
        self.finalize_step(ts)
    }

    pub fn tick(&mut self, now_ms: u64) -> Option<[i64; SNAPSHOT_ARRAY_LEN]> {
        let ts = now_ms.max(self.last_now_ms);
        self.last_now_ms = ts;

        let expired = self.domain.expire_transients(ts);

        // Advance ongoing call duration cleanly inside Rust
        if self.domain.call.is_active && self.domain.call.phase == CallPhase::Ongoing {
            if self.domain.call.last_tick_ms == 0 {
                self.domain.call.last_tick_ms = ts;
            } else if ts.saturating_sub(self.domain.call.last_tick_ms) >= 1000 {
                let delta_sec = (ts.saturating_sub(self.domain.call.last_tick_ms) / 1000) as i32;
                self.domain.call.duration_seconds =
                    self.domain.call.duration_seconds.saturating_add(delta_sec);
                self.domain.call.last_tick_ms += (delta_sec as u64) * 1000;
            }
        }

        let repaired = self
            .recovery
            .sanitize_periodic(&mut self.domain, &mut self.media, ts);

        // Check auto-collapse deadline or post-collapse grace window
        let grace_just_ended = self.domain.post_collapse_grace_until_ms > 0
            && ts >= self.domain.post_collapse_grace_until_ms;
        if grace_just_ended {
            self.domain.post_collapse_grace_until_ms = 0;
        }

        let auto_collapse_due = self.domain.mode == CapsuleMode::Expanded
            && self.domain.auto_collapse_deadline_ms > 0
            && ts >= self.domain.auto_collapse_deadline_ms;

        if !expired && !repaired && !grace_just_ended && !auto_collapse_due {
            return None;
        }

        self.finalize_step(ts)
    }

    pub fn snapshot_if_newer(
        &self,
        last_seen_version: i64,
        now_ms: u64,
    ) -> Option<[i64; SNAPSHOT_ARRAY_LEN]> {
        if (self.state_version as i64) <= last_seen_version {
            return None;
        }
        Some(encode_snapshot(
            self.state_version,
            &self.domain,
            &self.media,
            &self.anim,
            &self.lifecycle,
            now_ms.max(self.last_now_ms),
        ))
    }

    pub fn diagnostics(&self) -> [i64; DIAGNOSTICS_ARRAY_LEN] {
        encode_diagnostics(
            self.state_version,
            &self.queue,
            &self.media,
            &self.lifecycle,
            &self.recovery,
        )
    }

    fn bump_activity(&mut self) {
        self.domain.activity_event_seq = self.domain.activity_event_seq.saturating_add(1);
    }

    fn schedule_auto_collapse(&mut self, now_ms: u64) {
        if self.domain.mode == CapsuleMode::Expanded
            && self.config.auto_collapse_seconds > 0
            && !self.domain.call.is_active
        {
            self.domain.auto_collapse_deadline_ms =
                now_ms.saturating_add((self.config.auto_collapse_seconds as u64) * 1000);
        } else {
            self.domain.auto_collapse_deadline_ms = 0;
        }
    }

    fn apply_event(&mut self, ev: EngineEvent) {
        let now_ms = ev.timestamp_ms;
        match ev.event_type {
            EventType::MusicStarted | EventType::MusicResumed | EventType::TrackChanged => {
                let status = if (ev.flag_bits & 1) != 0 {
                    PlaybackStatus::Playing
                } else {
                    PlaybackStatus::Paused
                };
                let can_seek = (ev.flag_bits & 2) != 0;
                let is_fav = (ev.flag_bits & 4) != 0;
                let speed_milli = ((ev.flag_bits >> 8) & 0xFFFF).max(250);
                let repeat_mode = (ev.flag_bits >> 24) & 0xF;

                let (changed, track_changed) = self.media.apply_session_update(
                    status,
                    &ev.str_a,
                    &ev.str_b,
                    &ev.str_c,
                    &ev.str_d,
                    "",
                    ev.arg2,
                    ev.arg1,
                    ev.arg0,
                    speed_milli,
                    can_seek,
                    repeat_mode,
                    is_fav,
                    now_ms,
                );
                if status == PlaybackStatus::Playing && !self.media.is_current_track_dismissed() {
                    if self.domain.mode == CapsuleMode::DismissedToNotification && track_changed {
                        self.domain.mode = CapsuleMode::Mini;
                    }
                    if !self.domain.call.is_active
                        && (ev.event_type == EventType::MusicStarted
                            || (track_changed && changed))
                    {
                        self.domain.unsuppress(ActiveCard::Music);
                        self.domain.selected_card = ActiveCard::Music;
                    }
                }
            }
            EventType::MusicPaused => {
                self.media
                    .set_playback_status(PlaybackStatus::Paused, ev.arg0, now_ms);
            }
            EventType::MusicStopped => {
                self.media.clear_session(now_ms);
                if self.domain.mode == CapsuleMode::DismissedToNotification
                    && !self.domain.call.is_active
                {
                    self.domain.mode = CapsuleMode::Hidden;
                }
            }
            EventType::PlaybackProgress => {
                self.media
                    .apply_progress_tick(ev.arg0, ev.arg1, ev.arg2, now_ms);
            }
            EventType::NotificationReceived => {
                self.domain.unsuppress(ActiveCard::Notification);
                let ttl = if ev.arg0 > 0 { ev.arg0 as u64 } else { 4500 };
                self.domain.notification_alert.activate(now_ms, ttl);
                if !self.domain.call.is_active {
                    self.domain.selected_card = ActiveCard::Notification;
                    self.bump_activity();
                }
            }
            EventType::CallStarted => {
                let phase = match ev.arg0 {
                    1 => CallPhase::IncomingRinging,
                    2 => CallPhase::OutgoingRinging,
                    _ => CallPhase::Ongoing,
                };
                // Guard against resurrecting a call with strictly older source_seq
                if ev.source_seq > 0 && ev.source_seq < self.domain.call.source_seq {
                    return;
                }
                let was_active = self.domain.call.is_active;
                let keep_dur = was_active
                    && self.domain.call.phase == CallPhase::Ongoing
                    && phase == CallPhase::Ongoing;
                self.domain.call.is_active = true;
                self.domain.call.phase = phase;
                if !keep_dur {
                    self.domain.call.duration_seconds = ev.arg1.max(0) as i32;
                }
                self.domain.call.last_tick_ms = now_ms;
                if ev.source_seq > 0 {
                    self.domain.call.source_seq = ev.source_seq;
                }
                self.domain.unsuppress(ActiveCard::Call);
                self.domain.selected_card = ActiveCard::Call;
                if self.domain.mode == CapsuleMode::DismissedToNotification {
                    self.domain.mode = CapsuleMode::Mini;
                }
                if !was_active {
                    self.bump_activity();
                }
                self.domain.auto_collapse_deadline_ms = 0;
            }
            EventType::CallEnded => {
                if ev.source_seq > 0 && ev.source_seq < self.domain.call.source_seq {
                    return;
                }
                self.domain.call.is_active = false;
                self.domain.call.phase = CallPhase::None;
                self.domain.call.duration_seconds = 0;
                self.domain.call.last_tick_ms = 0;
                if ev.source_seq > 0 {
                    self.domain.call.source_seq = ev.source_seq;
                }
                if self.domain.selected_card == ActiveCard::Call {
                    self.domain.selected_card = ActiveCard::Music;
                }
                self.schedule_auto_collapse(now_ms);
            }
            EventType::FlashlightEnabled => {
                let was_on = self.domain.flashlight_on;
                self.domain.flashlight_on = true;
                self.domain.unsuppress(ActiveCard::Flashlight);
                if !self.domain.call.is_active {
                    self.domain.selected_card = ActiveCard::Flashlight;
                }
                if !was_on {
                    self.bump_activity();
                }
            }
            EventType::FlashlightDisabled => {
                self.domain.flashlight_on = false;
                if self.domain.selected_card == ActiveCard::Flashlight {
                    self.domain.selected_card = ActiveCard::Music;
                }
            }
            EventType::CapsuleExpanded => {
                self.domain.mode = CapsuleMode::Expanded;
                self.domain.post_collapse_grace_until_ms = 0;
                if let Some(primary) = self
                    .domain
                    .resolve_primary_mini_card(&self.media, &self.config)
                {
                    self.domain.expanded_tab = primary;
                }
                self.schedule_auto_collapse(now_ms);
            }
            EventType::CapsuleCollapsed => {
                if self.domain.mode == CapsuleMode::Expanded {
                    self.domain.mode = CapsuleMode::Mini;
                }
                self.domain.auto_collapse_deadline_ms = 0;
                if (ev.flag_bits & 1) != 0 && self.media.has_active_track() {
                    self.domain.post_collapse_grace_until_ms = now_ms.saturating_add(1100);
                }
            }
            EventType::CapsuleDismissed => {
                // Swipe dismiss can suppress transient card or dismiss whole capsule to notification
                if (ev.flag_bits & 1) != 0 {
                    if let Some(primary) = self
                        .domain
                        .resolve_primary_mini_card(&self.media, &self.config)
                    {
                        if primary.is_auto_suppressible_on_swipe_dismiss() {
                            self.domain.suppress(primary);
                            return;
                        }
                    }
                }
                if self.media.has_active_track() {
                    self.media.mark_dismissed_current_track();
                }
                self.domain.mode = CapsuleMode::DismissedToNotification;
                self.domain.auto_collapse_deadline_ms = 0;
                self.domain.post_collapse_grace_until_ms = 0;
            }
            EventType::CapsuleRestored => {
                self.media.clear_dismissed_track();
                self.domain.mode = if (ev.flag_bits & 1) != 0 {
                    CapsuleMode::Expanded
                } else {
                    CapsuleMode::Mini
                };
                self.schedule_auto_collapse(now_ms);
            }
            EventType::ServiceRestarted => {
                let coord = ServiceCoordinator::from_i32(ev.arg0 as i32);
                self.lifecycle.on_service_restarted(coord, now_ms);
                self.recovery.recover_on_restart(
                    &mut self.domain,
                    &mut self.media,
                    &mut self.queue,
                    &self.lifecycle,
                    now_ms,
                );
            }
            EventType::AppForeground => {
                self.lifecycle.on_app_foreground(&ev.str_a, now_ms);
            }
            EventType::AppBackground => {
                self.lifecycle.on_app_background(now_ms);
            }
            EventType::BatteryUpdated => {
                self.domain.battery_pct = ev.arg0 as i32;
                self.domain.battery_tier = ev.arg1 as i32;
                let was_charging = self.domain.battery_charging;
                self.domain.battery_charging = (ev.flag_bits & 1) != 0;
                let show_alert = (ev.flag_bits & 2) != 0;
                if show_alert {
                    self.domain.unsuppress(ActiveCard::Battery);
                    let ttl = if (ev.flag_bits & 4) != 0 { 6500 } else { 5500 };
                    self.domain.battery_alert.activate(now_ms, ttl);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Battery;
                    }
                    if !was_charging && self.domain.battery_charging {
                        self.bump_activity();
                    }
                }
            }
            EventType::NetworkUpdated => {
                self.domain.network_type = ev.arg0 as i32;
                if ev.arg1 != 0 {
                    self.domain.unsuppress(ActiveCard::Network);
                    self.domain.network_alert.activate(now_ms, 3800);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Network;
                    }
                    self.bump_activity();
                } else {
                    self.domain.network_alert.clear();
                }
            }
            EventType::VolumeUpdated => {
                self.domain.volume_muted = ev.arg2 != 0;
                let show_banner = (ev.flag_bits & 1) != 0;
                if show_banner {
                    self.domain.unsuppress(ActiveCard::Volume);
                    self.domain.volume_alert.activate(now_ms, 2200);
                    self.domain.volume_pulse_seq =
                        self.domain.volume_pulse_seq.saturating_add(1);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Volume;
                    }
                    self.bump_activity();
                }
            }
            EventType::RingerUpdated => {
                self.domain.sound_mode = ev.arg0 as i32;
                if ev.arg1 != 0 {
                    self.domain.unsuppress(ActiveCard::Ringer);
                    self.domain.ringer_alert.activate(now_ms, 3500);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Ringer;
                    }
                    self.bump_activity();
                } else {
                    self.domain.ringer_alert.clear();
                }
            }
            EventType::BluetoothUpdated => {
                self.domain.bluetooth_connected = ev.arg0 != 0;
                if !self.domain.bluetooth_connected {
                    self.domain.bluetooth_alert.clear();
                } else if ev.arg2 != 0 {
                    self.domain.unsuppress(ActiveCard::Bluetooth);
                    self.domain.bluetooth_alert.activate(now_ms, 5500);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Bluetooth;
                    }
                    self.bump_activity();
                }
            }
            EventType::TimerUpdated => {
                let was_active = self.domain.timer_active;
                self.domain.timer_active = (ev.flag_bits & 1) != 0;
                self.domain.timer_running = (ev.flag_bits & 2) != 0;
                let activate_banner = (ev.flag_bits & 8) != 0;
                if self.domain.timer_active && (!was_active || activate_banner) {
                    self.domain.unsuppress(ActiveCard::Timer);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Timer;
                    }
                    self.bump_activity();
                }
            }
            EventType::TimerCleared => {
                self.domain.timer_active = false;
                self.domain.timer_running = false;
                self.queue.cancel_domain(EventDomain::Timer);
            }
            EventType::SleepTimerUpdated => {
                let active = (ev.flag_bits & 1) != 0;
                let was_active = self.domain.sleep_timer_active;
                self.domain.sleep_timer_active = active;
                if active && !was_active {
                    self.domain.unsuppress(ActiveCard::SleepTimer);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::SleepTimer;
                    }
                    self.bump_activity();
                }
            }
            EventType::FocusUpdated => {
                let active = (ev.flag_bits & 1) != 0;
                let running = (ev.flag_bits & 2) != 0;
                let was_active = self.domain.focus_active;
                self.domain.focus_active = active;
                self.domain.focus_running = running;
                if active && !was_active {
                    self.domain.unsuppress(ActiveCard::Focus);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Focus;
                    }
                    self.bump_activity();
                }
            }
            EventType::WeatherUpdated => {
                self.domain.weather_loaded = (ev.flag_bits & 1) != 0;
                self.domain.weather_warning = (ev.flag_bits & 2) != 0;
                let activate = (ev.flag_bits & 4) != 0;
                if activate {
                    self.domain.unsuppress(ActiveCard::Weather);
                    self.domain.weather_alert.activate(now_ms, 8000);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Weather;
                    }
                    self.bump_activity();
                }
            }
            EventType::PrayerUpdated => {
                self.domain.prayer_loaded = (ev.flag_bits & 1) != 0;
                self.domain.prayer_pre_adhan = (ev.flag_bits & 2) != 0;
                let activate = (ev.flag_bits & 4) != 0;
                if activate {
                    self.domain.unsuppress(ActiveCard::Prayer);
                    self.domain.prayer_alert.activate(now_ms, 9000);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Prayer;
                    }
                    self.bump_activity();
                }
            }
            EventType::FootballUpdated => {
                self.domain.football_has_live = (ev.flag_bits & 1) != 0;
                self.domain.football_current_live = (ev.flag_bits & 2) != 0;
                let activate_alert = (ev.flag_bits & 4) != 0;
                let is_goal = (ev.flag_bits & 8) != 0;
                let is_preview = (ev.flag_bits & 16) != 0;
                if is_goal && self.config.enable_goal_burst && !self.domain.is_suppressed(ActiveCard::Football) {
                    self.domain.goal_burst_seq = self.domain.goal_burst_seq.saturating_add(1);
                }
                if activate_alert {
                    self.domain.unsuppress(ActiveCard::Football);
                    let ttl = if is_preview { 15_000 } else { 9_000 };
                    self.domain.football_alert.activate(now_ms, ttl);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Football;
                    }
                    self.bump_activity();
                }
            }
            EventType::NavigationUpdated => {
                let active = (ev.flag_bits & 1) != 0;
                let was_active = self.domain.navigation_active;
                self.domain.navigation_active = active;
                if active && (!was_active || (ev.flag_bits & 2) != 0) {
                    self.domain.unsuppress(ActiveCard::Navigation);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Navigation;
                    }
                    if !was_active {
                        self.bump_activity();
                    }
                }
            }
            EventType::DeliveryUpdated => {
                let active = (ev.flag_bits & 1) != 0;
                let was_active = self.domain.delivery_active;
                self.domain.delivery_active = active;
                if active && (!was_active || (ev.flag_bits & 2) != 0) {
                    self.domain.unsuppress(ActiveCard::Delivery);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Delivery;
                    }
                    self.bump_activity();
                }
            }
            EventType::PrivacyUpdated => {
                let active = (ev.flag_bits & 1) != 0;
                let was_active = self.domain.privacy_active;
                self.domain.privacy_active = active;
                if active && !was_active {
                    self.domain.unsuppress(ActiveCard::Privacy);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Privacy;
                    }
                    self.bump_activity();
                }
            }
            EventType::DownloadUpdated => {
                let active = (ev.flag_bits & 1) != 0;
                let was_active = self.domain.download_active;
                self.domain.download_active = active;
                if active {
                    self.domain.download_expires_at_ms = now_ms.saturating_add(30_000);
                    if !was_active || (ev.flag_bits & 2) != 0 {
                        self.domain.unsuppress(ActiveCard::Download);
                        if !self.domain.call.is_active {
                            self.domain.selected_card = ActiveCard::Download;
                        }
                        self.bump_activity();
                    }
                } else {
                    self.domain.download_expires_at_ms = 0;
                }
            }
            EventType::StepsUpdated => {
                if (ev.flag_bits & 1) != 0 {
                    self.domain.unsuppress(ActiveCard::Steps);
                    self.domain.steps_alert.activate(now_ms, 8000);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Steps;
                    }
                    self.bump_activity();
                }
            }
            EventType::CompassUpdated => {
                let active = (ev.flag_bits & 1) != 0;
                let was_active = self.domain.compass_active;
                self.domain.compass_active = active;
                if active && !was_active {
                    self.domain.unsuppress(ActiveCard::Compass);
                    if !self.domain.call.is_active {
                        self.domain.selected_card = ActiveCard::Compass;
                    }
                    self.bump_activity();
                }
            }
            EventType::ClockUpdated => {
                if (ev.flag_bits & 1) != 0 {
                    self.domain.clock_alert.activate(now_ms, 8000);
                    self.bump_activity();
                } else {
                    self.domain.clock_alert.clear();
                }
            }
            EventType::CardSuppressed => {
                if let Some(card) = ActiveCard::from_i32(ev.arg0 as i32) {
                    if (ev.flag_bits & 1) != 0 {
                        self.domain.suppress(card);
                    } else {
                        self.domain.unsuppress(card);
                    }
                }
            }
            EventType::CardSelected => {
                if (ev.flag_bits & 2) != 0 {
                    self.domain
                        .cycle_mini_card(&self.media, &self.config, ev.arg1 as i32, now_ms);
                } else if let Some(card) = ActiveCard::from_i32(ev.arg0 as i32) {
                    self.domain.unsuppress(card);
                    if (ev.flag_bits & 4) != 0
                        && matches!(self.domain.selected_card, to_c if to_c != card)
                        && (card == ActiveCard::Music || card == ActiveCard::Ringer)
                        && self.domain.selected_card.is_auto_suppressible_on_audio_switch()
                    {
                        self.domain.suppress(self.domain.selected_card);
                    }
                    if card != ActiveCard::QuickControls {
                        self.domain.selected_card = card;
                    }
                    if self.domain.mode == CapsuleMode::Expanded {
                        self.domain.expanded_tab = card;
                        self.schedule_auto_collapse(now_ms);
                    }
                    if (ev.flag_bits & 1) != 0 {
                        self.bump_activity();
                    }
                }
            }
            EventType::MorphTriggered => {
                self.domain.morph_active = true;
                self.domain.morph_kind = ev.arg0 as i32;
                let dur = if ev.arg1 > 0 { ev.arg1 as u64 } else { 1430 };
                self.domain.morph_expires_at_ms = now_ms.saturating_add(dur);
                self.domain.morph_impact_seq =
                    self.domain.morph_impact_seq.saturating_add(1);
                self.bump_activity();
            }
            EventType::MorphCleared => {
                self.domain.morph_active = false;
                self.domain.morph_expires_at_ms = 0;
            }
            EventType::ScreenOrientationChanged => {
                let prev_screen = self.lifecycle.is_screen_on;
                self.lifecycle.is_screen_on = (ev.flag_bits & 1) != 0;
                self.lifecycle.is_landscape = (ev.flag_bits & 2) != 0;
                if prev_screen && !self.lifecycle.is_screen_on && self.domain.mode == CapsuleMode::Expanded {
                    self.domain.mode = CapsuleMode::Mini;
                    self.domain.auto_collapse_deadline_ms = 0;
                }
            }
            EventType::ActiveCoordinatorChanged => {
                let coord = ServiceCoordinator::from_i32(ev.arg0 as i32);
                let connected = (ev.flag_bits & 1) != 0;
                self.lifecycle.elect_coordinator(coord, connected);
            }
        }
    }

    fn finalize_step(&mut self, now_ms: u64) -> Option<[i64; SNAPSHOT_ARRAY_LEN]> {
        let is_landscape_hidden =
            self.config.hide_in_landscape && self.lifecycle.is_landscape;
        self.domain.recompute_arbitration(
            &self.media,
            &self.config,
            is_landscape_hidden,
            self.lifecycle.is_screen_on,
            now_ms,
        );
        self.anim = AnimationEngineState::compute(
            &self.domain,
            &self.media,
            &self.config,
            self.lifecycle.is_screen_on,
            is_landscape_hidden,
        );

        let new_hash = self.compute_snapshot_hash(now_ms);
        if new_hash == self.last_emitted_hash {
            return None;
        }
        self.last_emitted_hash = new_hash;
        self.state_version = self.state_version.saturating_add(1);
        Some(encode_snapshot(
            self.state_version,
            &self.domain,
            &self.media,
            &self.anim,
            &self.lifecycle,
            now_ms,
        ))
    }

    fn compute_snapshot_hash(&self, now_ms: u64) -> u64 {
        let snap = encode_snapshot(
            0, // exclude version itself from hash comparison
            &self.domain,
            &self.media,
            &self.anim,
            &self.lifecycle,
            now_ms,
        );
        let mut h: u64 = 0xcbf29ce484222325;
        for &val in snap.iter().skip(1) {
            h ^= val as u64;
            h = h.wrapping_mul(0x100000001b3);
        }
        h
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn mk_event(
        event_type: EventType,
        ts: u64,
        seq: u64,
        arg0: i64,
        arg1: i64,
        arg2: i64,
        flag_bits: i32,
        str_a: &str,
        str_c: &str,
    ) -> EngineEvent {
        EngineEvent {
            event_type,
            priority: event_type.default_priority(),
            timestamp_ms: ts,
            source_seq: seq,
            generation: 0,
            arg0,
            arg1,
            arg2,
            flag_bits,
            str_a: str_a.to_string(),
            str_b: "Player".to_string(),
            str_c: str_c.to_string(),
            str_d: "Artist".to_string(),
        }
    }

    #[test]
    fn test_all_17_core_events_and_priority() {
        let mut engine = CapsuleEngine::new();
        // 1. MUSIC_STARTED (Spotify)
        let snap = engine.dispatch_event(mk_event(
            EventType::MusicStarted,
            1000,
            1,
            5000,
            200_000,
            101,
            1 | (1000 << 8),
            "com.spotify.music",
            "Blinding Lights",
        ));
        assert!(snap.is_some());
        assert_eq!(engine.domain.primary_mini_card, Some(ActiveCard::Music));
        assert_eq!(engine.domain.mode, CapsuleMode::Mini);
        assert!(engine.anim.should_run_waveform_ticker);

        // 2. PLAYBACK_PROGRESS extrapolation & dedup
        let _ = engine.dispatch_event(mk_event(
            EventType::PlaybackProgress,
            1500,
            2,
            6000,
            200_000,
            101,
            0,
            "com.spotify.music",
            "",
        ));
        // Exact duplicate within 140ms dedup window should be dropped
        let dup = engine.dispatch_event(mk_event(
            EventType::PlaybackProgress,
            1550,
            3,
            6050,
            200_000,
            101,
            0,
            "com.spotify.music",
            "",
        ));
        assert!(dup.is_none());
        assert_eq!(engine.queue.deduplicated_count, 1);

        // 3. NOTIFICATION_RECEIVED overrides music temporarily, then expires cleanly back to MUSIC
        engine.dispatch_event(mk_event(
            EventType::NotificationReceived,
            2000,
            1,
            4500,
            0,
            0,
            0,
            "com.whatsapp",
            "Hello",
        ));
        assert_eq!(
            engine.domain.primary_mini_card,
            Some(ActiveCard::Notification)
        );
        assert_eq!(
            engine.domain.secondary_mini_card,
            Some(ActiveCard::Music)
        );

        // 4. CALL_STARTED has Critical priority over Notification & Music
        engine.dispatch_event(mk_event(
            EventType::CallStarted,
            2100,
            1,
            1, // INCOMING_RINGING
            0,
            0,
            0,
            "com.android.dialer",
            "Caller",
        ));
        assert_eq!(engine.domain.primary_mini_card, Some(ActiveCard::Call));

        // Notification expiry while call is active must NOT clobber Call!
        engine.tick(7000);
        assert_eq!(engine.domain.primary_mini_card, Some(ActiveCard::Call));

        // 5. CALL_ENDED restores Music cleanly
        engine.dispatch_event(mk_event(
            EventType::CallEnded,
            8000,
            2,
            0,
            0,
            0,
            0,
            "",
            "",
        ));
        assert_eq!(engine.domain.primary_mini_card, Some(ActiveCard::Music));

        // 6. CAPSULE_EXPANDED & CAPSULE_COLLAPSED & CAPSULE_DISMISSED
        engine.dispatch_event(mk_event(
            EventType::CapsuleExpanded,
            9000,
            1,
            0,
            0,
            0,
            0,
            "",
            "",
        ));
        assert_eq!(engine.domain.mode, CapsuleMode::Expanded);

        engine.dispatch_event(mk_event(
            EventType::CapsuleCollapsed,
            9500,
            2,
            0,
            0,
            0,
            1,
            "",
            "",
        ));
        assert_eq!(engine.domain.mode, CapsuleMode::Mini);

        // 7. MUSIC_PAUSED freezes waveform ticker (saves GPU/CPU!)
        engine.dispatch_event(mk_event(
            EventType::MusicPaused,
            10_000,
            10,
            14_000,
            0,
            0,
            0,
            "com.spotify.music",
            "",
        ));
        assert!(!engine.anim.should_run_waveform_ticker);

        // 8. MUSIC_RESUMED + TRACK_CHANGED (YouTube Music)
        engine.dispatch_event(mk_event(
            EventType::TrackChanged,
            11_000,
            11,
            0,
            180_000,
            202,
            1 | (1000 << 8),
            "com.google.android.apps.youtube.music",
            "New Song",
        ));
        assert!(engine.anim.should_run_waveform_ticker);

        // 9. FLASHLIGHT_ENABLED / DISABLED
        engine.dispatch_event(mk_event(
            EventType::FlashlightEnabled,
            12_000,
            1,
            0,
            0,
            0,
            0,
            "",
            "",
        ));
        assert_eq!(engine.domain.primary_mini_card, Some(ActiveCard::Flashlight));
        engine.dispatch_event(mk_event(
            EventType::FlashlightDisabled,
            12_500,
            2,
            0,
            0,
            0,
            0,
            "",
            "",
        ));
        assert_eq!(engine.domain.primary_mini_card, Some(ActiveCard::Music));

        // 10. APP_FOREGROUND / APP_BACKGROUND / SERVICE_RESTARTED
        engine.dispatch_event(mk_event(
            EventType::AppForeground,
            13_000,
            1,
            0,
            0,
            0,
            0,
            "com.spotify.music",
            "",
        ));
        assert!(engine.lifecycle.app_in_foreground);
        engine.dispatch_event(mk_event(
            EventType::AppBackground,
            13_500,
            2,
            0,
            0,
            0,
            0,
            "",
            "",
        ));
        assert!(!engine.lifecycle.app_in_foreground);
        engine.dispatch_event(mk_event(
            EventType::ServiceRestarted,
            14_000,
            3,
            2,
            0,
            0,
            0,
            "",
            "",
        ));
        assert_eq!(engine.lifecycle.service_restart_count, 1);

        // 11. CAPSULE_DISMISSED & MUSIC_STOPPED
        engine.dispatch_event(mk_event(
            EventType::CapsuleDismissed,
            15_000,
            3,
            0,
            0,
            0,
            0,
            "",
            "",
        ));
        assert_eq!(engine.domain.mode, CapsuleMode::DismissedToNotification);

        engine.dispatch_event(mk_event(
            EventType::MusicStopped,
            16_000,
            12,
            0,
            0,
            0,
            0,
            "com.google.android.apps.youtube.music",
            "",
        ));
        assert_eq!(engine.media.status, PlaybackStatus::Stopped);
        assert_eq!(engine.domain.mode, CapsuleMode::Hidden);
    }

    #[test]
    fn test_out_of_order_and_cancellation_safety() {
        let mut engine = CapsuleEngine::new();
        // Start call at seq=5, ts=5000
        engine.dispatch_event(mk_event(
            EventType::CallStarted,
            5000,
            5,
            3,
            0,
            0,
            0,
            "com.whatsapp",
            "Alice",
        ));
        assert!(engine.domain.call.is_active);

        // End call at seq=6, ts=6000
        engine.dispatch_event(mk_event(
            EventType::CallEnded,
            6000,
            6,
            0,
            0,
            0,
            0,
            "",
            "",
        ));
        assert!(!engine.domain.call.is_active);

        // Late out-of-order CallStarted with older seq=4, ts=4800 MUST be dropped
        engine.dispatch_event(mk_event(
            EventType::CallStarted,
            4800,
            4,
            1,
            0,
            0,
            0,
            "com.whatsapp",
            "Alice",
        ));
        assert!(!engine.domain.call.is_active);
        assert_eq!(engine.queue.out_of_order_dropped, 1);
    }

    #[test]
    fn test_aura_ticker_disabled_when_static_or_hidden() {
        let mut engine = CapsuleEngine::new();
        let mut cfg = EngineConfig::default();
        cfg.aura_animation_index = 0; // Static
        engine.update_config(cfg, 1000);
        engine.dispatch_event(mk_event(
            EventType::MusicStarted,
            1000,
            1,
            0,
            100_000,
            1,
            1 | (1000 << 8),
            "com.spotify.music",
            "Track",
        ));
        assert!(!engine.anim.should_run_aura_ticker);

        cfg.aura_animation_index = 2; // Live aura
        engine.update_config(cfg, 1100);
        assert!(engine.anim.should_run_aura_ticker);

        // Screen off stops tickers
        engine.dispatch_event(mk_event(
            EventType::ScreenOrientationChanged,
            1200,
            1,
            0,
            0,
            0,
            0, // screen_on = false
            "",
            "",
        ));
        assert!(!engine.anim.capsule_visible);
        assert!(!engine.anim.should_run_aura_ticker);
        assert!(!engine.anim.should_run_waveform_ticker);
    }

    #[test]
    fn test_dual_pill_navigation_music_and_cycle() {
        let mut engine = CapsuleEngine::new();
        engine.dispatch_event(mk_event(
            EventType::MusicStarted,
            1000,
            1,
            0,
            240_000,
            11,
            1 | (1000 << 8),
            "com.spotify.music",
            "Track A",
        ));
        engine.dispatch_event(mk_event(
            EventType::NavigationUpdated,
            1200,
            1,
            0,
            0,
            0,
            1 | 2,
            "com.google.android.apps.maps",
            "Turn right",
        ));
        assert_eq!(
            engine.domain.primary_mini_card,
            Some(ActiveCard::Navigation)
        );
        assert_eq!(
            engine.domain.secondary_mini_card,
            Some(ActiveCard::Music)
        );
        assert!(engine.anim.dual_pill_active);
        assert!(engine.domain.liquid_split_seq >= 1);

        // Cycle mini card forward -> switches primary to Music and secondary stays Navigation
        engine.dispatch_event(mk_event(
            EventType::CardSelected,
            1300,
            1,
            0,
            1,
            0,
            2,
            "",
            "",
        ));
        assert_eq!(engine.domain.primary_mini_card, Some(ActiveCard::Music));
        assert_eq!(
            engine.domain.secondary_mini_card,
            Some(ActiveCard::Navigation)
        );
    }

    #[test]
    fn test_media_extrapolation_and_app_switch_continuity() {
        let mut engine = CapsuleEngine::new();
        engine.dispatch_event(mk_event(
            EventType::MusicStarted,
            10_000,
            1,
            20_000,
            180_000,
            55,
            1 | (1000 << 8),
            "com.spotify.music",
            "Track B",
        ));
        // Switch app to launcher / background: music MUST persist and extrapolate
        engine.dispatch_event(mk_event(
            EventType::AppForeground,
            12_000,
            1,
            0,
            0,
            0,
            0,
            "com.android.launcher3",
            "",
        ));
        assert_eq!(engine.media.status, PlaybackStatus::Playing);
        assert_eq!(engine.media.estimated_position_ms(15_000), 25_000);

        // Pause freezes position at 25_000
        engine.dispatch_event(mk_event(
            EventType::MusicPaused,
            15_000,
            2,
            -1,
            0,
            0,
            0,
            "com.spotify.music",
            "",
        ));
        assert_eq!(engine.media.estimated_position_ms(20_000), 25_000);
    }

    #[test]
    fn test_concurrent_stress_events_no_corruption() {
        use std::sync::{Arc, Mutex};
        use std::thread;

        let engine = Arc::new(Mutex::new(CapsuleEngine::new()));
        let mut handles = Vec::new();
        for tid in 0..4u64 {
            let eng = Arc::clone(&engine);
            handles.push(thread::spawn(move || {
                for step in 1..=60u64 {
                    let ts = 1000 + step * 50 + tid * 5;
                    let ev = match (step + tid) % 5 {
                        0 => mk_event(
                            EventType::PlaybackProgress,
                            ts,
                            step,
                            (step * 1000) as i64,
                            300_000,
                            99,
                            0,
                            "com.spotify.music",
                            "",
                        ),
                        1 => mk_event(
                            EventType::BatteryUpdated,
                            ts,
                            step,
                            (50 + (step % 50)) as i64,
                            1,
                            0,
                            1 | 2,
                            "",
                            "",
                        ),
                        2 => mk_event(
                            EventType::VolumeUpdated,
                            ts,
                            step,
                            (step % 15) as i64,
                            15,
                            0,
                            1,
                            "",
                            "",
                        ),
                        3 => mk_event(
                            EventType::FootballUpdated,
                            ts,
                            step,
                            0,
                            0,
                            0,
                            1 | 2 | 4 | 8,
                            "",
                            "",
                        ),
                        _ => mk_event(
                            EventType::MusicStarted,
                            ts,
                            step,
                            (step * 1000) as i64,
                            300_000,
                            99,
                            1 | (1000 << 8),
                            "com.spotify.music",
                            "Stress Track",
                        ),
                    };
                    let mut guard = eng.lock().unwrap();
                    guard.dispatch_event(ev);
                    guard.tick(ts + 25);
                }
            }));
        }
        for h in handles {
            h.join().unwrap();
        }
        let mut guard = engine.lock().unwrap();
        guard.dispatch_event(mk_event(
            EventType::ServiceRestarted,
            20_000,
            1,
            1,
            0,
            0,
            0,
            "",
            "",
        ));
        let diag = guard.diagnostics();
        assert!(diag[1] > 0); // total_enqueued
        assert!(diag[8] == 1); // service_restart_count
        assert!(diag[9] >= 1); // recovery_count
    }
}
