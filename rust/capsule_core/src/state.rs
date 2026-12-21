use crate::media::MediaEngineState;

#[repr(i32)]
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum ActiveCard {
    Music = 0,
    Battery = 1,
    Call = 2,
    Timer = 3,
    SleepTimer = 4,
    Steps = 5,
    Weather = 6,
    Prayer = 7,
    Delivery = 8,
    Football = 9,
    Compass = 10,
    Focus = 11,
    Navigation = 12,
    Privacy = 13,
    Network = 14,
    Volume = 15,
    Notification = 16,
    Bluetooth = 17,
    Flashlight = 18,
    Ringer = 19,
    Download = 20,
    QuickControls = 21,
    Clock = 22,
}

impl ActiveCard {
    pub fn from_i32(v: i32) -> Option<Self> {
        match v {
            0 => Some(Self::Music),
            1 => Some(Self::Battery),
            2 => Some(Self::Call),
            3 => Some(Self::Timer),
            4 => Some(Self::SleepTimer),
            5 => Some(Self::Steps),
            6 => Some(Self::Weather),
            7 => Some(Self::Prayer),
            8 => Some(Self::Delivery),
            9 => Some(Self::Football),
            10 => Some(Self::Compass),
            11 => Some(Self::Focus),
            12 => Some(Self::Navigation),
            13 => Some(Self::Privacy),
            14 => Some(Self::Network),
            15 => Some(Self::Volume),
            16 => Some(Self::Notification),
            17 => Some(Self::Bluetooth),
            18 => Some(Self::Flashlight),
            19 => Some(Self::Ringer),
            20 => Some(Self::Download),
            21 => Some(Self::QuickControls),
            22 => Some(Self::Clock),
            _ => None,
        }
    }

    pub fn bit(self) -> u32 {
        1u32 << (self as u32)
    }

    pub fn is_auto_suppressible_on_audio_switch(self) -> bool {
        matches!(
            self,
            Self::Weather
                | Self::Football
                | Self::Prayer
                | Self::Steps
                | Self::Notification
                | Self::Battery
                | Self::Bluetooth
                | Self::Network
                | Self::Volume
        )
    }

    pub fn is_auto_suppressible_on_swipe_dismiss(self) -> bool {
        self.is_auto_suppressible_on_audio_switch() || self == Self::Ringer
    }
}

#[repr(i32)]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CapsuleMode {
    Hidden = 0,
    Mini = 1,
    Expanded = 2,
    DismissedToNotification = 3,
}

#[repr(i32)]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CallPhase {
    None = 0,
    IncomingRinging = 1,
    OutgoingRinging = 2,
    Ongoing = 3,
}

#[derive(Debug, Clone, Copy)]
pub struct EngineConfig {
    pub service_enabled: bool,
    pub show_when_idle: bool,
    pub hide_in_landscape: bool,
    pub enable_dual_capsule: bool,
    pub auto_collapse_seconds: i32,
    pub aura_animation_index: i32,
    pub open_animation_index: i32,
    pub visualizer_style_index: i32,
    pub enable_battery_alerts: bool,
    pub enable_call_alerts: bool,
    pub enable_timer: bool,
    pub enable_notifications: bool,
    pub enable_bluetooth_alerts: bool,
    pub enable_flashlight_alert: bool,
    pub enable_ringer_alerts: bool,
    pub enable_download_progress: bool,
    pub enable_navigation_alerts: bool,
    pub enable_privacy_alerts: bool,
    pub enable_network_alerts: bool,
    pub enable_volume_alerts: bool,
    pub enable_steps_counter: bool,
    pub pin_steps: bool,
    pub enable_weather_alerts: bool,
    pub pin_weather: bool,
    pub enable_compass: bool,
    pub enable_focus_timer: bool,
    pub enable_delivery_alerts: bool,
    pub enable_football_scores: bool,
    pub pin_football: bool,
    pub enable_prayer_alerts: bool,
    pub pin_prayer: bool,
    pub enable_goal_burst: bool,
}

impl Default for EngineConfig {
    fn default() -> Self {
        Self {
            service_enabled: true,
            show_when_idle: false,
            hide_in_landscape: true,
            enable_dual_capsule: true,
            auto_collapse_seconds: 5,
            aura_animation_index: 1,
            open_animation_index: 0,
            visualizer_style_index: 0,
            enable_battery_alerts: true,
            enable_call_alerts: true,
            enable_timer: true,
            enable_notifications: true,
            enable_bluetooth_alerts: true,
            enable_flashlight_alert: true,
            enable_ringer_alerts: true,
            enable_download_progress: true,
            enable_navigation_alerts: true,
            enable_privacy_alerts: true,
            enable_network_alerts: true,
            enable_volume_alerts: true,
            enable_steps_counter: false,
            pin_steps: false,
            enable_weather_alerts: true,
            pin_weather: false,
            enable_compass: true,
            enable_focus_timer: true,
            enable_delivery_alerts: true,
            enable_football_scores: true,
            pin_football: false,
            enable_prayer_alerts: true,
            pin_prayer: false,
            enable_goal_burst: true,
        }
    }
}

#[derive(Debug, Default, Clone)]
pub struct CallDomainState {
    pub is_active: bool,
    pub phase: CallPhase,
    pub duration_seconds: i32,
    pub last_tick_ms: u64,
    pub source_seq: u64,
}

#[derive(Debug, Default, Clone)]
pub struct TransientFlag {
    pub active: bool,
    pub expires_at_ms: u64,
    pub generation: u64,
}

impl TransientFlag {
    pub fn activate(&mut self, now_ms: u64, ttl_ms: u64) {
        self.active = true;
        self.generation = self.generation.saturating_add(1);
        self.expires_at_ms = if ttl_ms > 0 {
            now_ms.saturating_add(ttl_ms)
        } else {
            0
        };
    }

    pub fn clear(&mut self) {
        self.active = false;
        self.expires_at_ms = 0;
        self.generation = self.generation.saturating_add(1);
    }

    pub fn expire_if_due(&mut self, now_ms: u64) -> bool {
        if self.active && self.expires_at_ms > 0 && now_ms >= self.expires_at_ms {
            self.active = false;
            self.expires_at_ms = 0;
            true
        } else {
            false
        }
    }
}

#[derive(Debug, Default, Clone)]
pub struct CapsuleDomainState {
    pub selected_card: ActiveCard,
    pub primary_mini_card: Option<ActiveCard>,
    pub secondary_mini_card: Option<ActiveCard>,
    pub expanded_tab: ActiveCard,
    pub mode: CapsuleMode,
    pub suppressed_mask: u32,
    pub activity_event_seq: u64,
    pub morph_active: bool,
    pub morph_kind: i32,
    pub morph_expires_at_ms: u64,
    pub morph_impact_seq: u64,
    pub goal_burst_seq: u64,
    pub liquid_split_seq: u64,
    pub volume_pulse_seq: u64,
    pub post_collapse_grace_until_ms: u64,
    pub auto_collapse_deadline_ms: u64,

    // Domain states
    pub call: CallDomainState,
    pub flashlight_on: bool,
    pub battery_charging: bool,
    pub battery_pct: i32,
    pub battery_tier: i32,
    pub battery_alert: TransientFlag,
    pub volume_alert: TransientFlag,
    pub volume_muted: bool,
    pub ringer_alert: TransientFlag,
    pub sound_mode: i32,
    pub network_alert: TransientFlag,
    pub network_type: i32,
    pub notification_alert: TransientFlag,
    pub bluetooth_connected: bool,
    pub bluetooth_alert: TransientFlag,
    pub timer_active: bool,
    pub timer_running: bool,
    pub sleep_timer_active: bool,
    pub focus_active: bool,
    pub focus_running: bool,
    pub navigation_active: bool,
    pub delivery_active: bool,
    pub privacy_active: bool,
    pub download_active: bool,
    pub download_expires_at_ms: u64,
    pub weather_loaded: bool,
    pub weather_warning: bool,
    pub weather_alert: TransientFlag,
    pub prayer_loaded: bool,
    pub prayer_pre_adhan: bool,
    pub prayer_alert: TransientFlag,
    pub football_has_live: bool,
    pub football_current_live: bool,
    pub football_alert: TransientFlag,
    pub steps_alert: TransientFlag,
    pub compass_active: bool,
    pub clock_alert: TransientFlag,
}

impl Default for ActiveCard {
    fn default() -> Self {
        Self::Music
    }
}

impl Default for CapsuleMode {
    fn default() -> Self {
        Self::Hidden
    }
}

impl Default for CallPhase {
    fn default() -> Self {
        Self::None
    }
}

impl CapsuleDomainState {
    pub fn is_suppressed(&self, card: ActiveCard) -> bool {
        (self.suppressed_mask & card.bit()) != 0
    }

    pub fn suppress(&mut self, card: ActiveCard) {
        if matches!(card, ActiveCard::Music | ActiveCard::Call | ActiveCard::QuickControls) {
            return;
        }
        self.suppressed_mask |= card.bit();
        match card {
            ActiveCard::Football => self.football_alert.clear(),
            ActiveCard::Weather => self.weather_alert.clear(),
            ActiveCard::Prayer => self.prayer_alert.clear(),
            ActiveCard::Steps => self.steps_alert.clear(),
            ActiveCard::Battery => self.battery_alert.clear(),
            ActiveCard::Notification => self.notification_alert.clear(),
            ActiveCard::Bluetooth => self.bluetooth_alert.clear(),
            ActiveCard::Network => self.network_alert.clear(),
            ActiveCard::Volume => self.volume_alert.clear(),
            ActiveCard::Ringer => self.ringer_alert.clear(),
            _ => {}
        }
    }

    pub fn unsuppress(&mut self, card: ActiveCard) {
        self.suppressed_mask &= !card.bit();
    }

    pub fn is_card_currently_active(
        &self,
        card: ActiveCard,
        media: &MediaEngineState,
        cfg: &EngineConfig,
    ) -> bool {
        if self.is_suppressed(card) {
            return false;
        }
        match card {
            ActiveCard::Ringer => self.ringer_alert.active && cfg.enable_ringer_alerts,
            ActiveCard::Volume => self.volume_alert.active && cfg.enable_volume_alerts,
            ActiveCard::Call => self.call.is_active && cfg.enable_call_alerts,
            ActiveCard::Network => self.network_alert.active && cfg.enable_network_alerts,
            ActiveCard::Battery => self.battery_alert.active && cfg.enable_battery_alerts,
            ActiveCard::Notification => self.notification_alert.active && cfg.enable_notifications,
            ActiveCard::Bluetooth => self.bluetooth_alert.active && cfg.enable_bluetooth_alerts,
            ActiveCard::Prayer => {
                cfg.enable_prayer_alerts
                    && self.prayer_loaded
                    && (self.prayer_alert.active || cfg.pin_prayer)
            }
            ActiveCard::Weather => {
                cfg.enable_weather_alerts && (cfg.pin_weather || self.weather_alert.active)
            }
            ActiveCard::Steps => {
                cfg.enable_steps_counter && (self.steps_alert.active || cfg.pin_steps)
            }
            ActiveCard::Delivery => self.delivery_active && cfg.enable_delivery_alerts,
            ActiveCard::Football => {
                cfg.enable_football_scores
                    && (self.football_alert.active
                        || (cfg.pin_football && (self.football_current_live || self.football_has_live)))
            }
            ActiveCard::Focus => cfg.enable_focus_timer && self.focus_active,
            ActiveCard::Compass => cfg.enable_compass && self.compass_active,
            ActiveCard::Navigation => self.navigation_active && cfg.enable_navigation_alerts,
            ActiveCard::Timer => self.timer_active && cfg.enable_timer,
            ActiveCard::SleepTimer => self.sleep_timer_active,
            ActiveCard::Download => self.download_active && cfg.enable_download_progress,
            ActiveCard::Flashlight => self.flashlight_on && cfg.enable_flashlight_alert,
            ActiveCard::Privacy => self.privacy_active && cfg.enable_privacy_alerts,
            ActiveCard::Music => media.has_active_track(),
            ActiveCard::QuickControls | ActiveCard::Clock => false,
        }
    }

    pub fn resolve_primary_mini_card(
        &self,
        media: &MediaEngineState,
        cfg: &EngineConfig,
    ) -> Option<ActiveCard> {
        const URGENT_ORDER: [ActiveCard; 7] = [
            ActiveCard::Call,
            ActiveCard::Volume,
            ActiveCard::Ringer,
            ActiveCard::Network,
            ActiveCard::Battery,
            ActiveCard::Notification,
            ActiveCard::Bluetooth,
        ];
        for urgent in URGENT_ORDER {
            if self.is_card_currently_active(urgent, media, cfg) {
                return Some(urgent);
            }
        }

        const PERSISTENT_ORDER: [ActiveCard; 14] = [
            ActiveCard::Navigation,
            ActiveCard::Delivery,
            ActiveCard::Timer,
            ActiveCard::Focus,
            ActiveCard::Download,
            ActiveCard::Flashlight,
            ActiveCard::Music,
            ActiveCard::Football,
            ActiveCard::Prayer,
            ActiveCard::Compass,
            ActiveCard::SleepTimer,
            ActiveCard::Privacy,
            ActiveCard::Steps,
            ActiveCard::Weather,
        ];

        if PERSISTENT_ORDER.contains(&self.selected_card)
            && self.is_card_currently_active(self.selected_card, media, cfg)
        {
            return Some(self.selected_card);
        }

        PERSISTENT_ORDER
            .into_iter()
            .find(|&c| self.is_card_currently_active(c, media, cfg))
    }

    pub fn resolve_secondary_mini_card(
        &self,
        media: &MediaEngineState,
        cfg: &EngineConfig,
        primary: Option<ActiveCard>,
    ) -> Option<ActiveCard> {
        if !cfg.enable_dual_capsule {
            return None;
        }
        let primary = primary?;
        const CANDIDATES: [ActiveCard; 14] = [
            ActiveCard::Call,
            ActiveCard::Navigation,
            ActiveCard::Delivery,
            ActiveCard::Timer,
            ActiveCard::Focus,
            ActiveCard::SleepTimer,
            ActiveCard::Download,
            ActiveCard::Music,
            ActiveCard::Football,
            ActiveCard::Prayer,
            ActiveCard::Flashlight,
            ActiveCard::Steps,
            ActiveCard::Weather,
            ActiveCard::Privacy,
        ];
        CANDIDATES.into_iter().find(|&candidate| {
            if candidate == primary || !self.is_card_currently_active(candidate, media, cfg) {
                return false;
            }
            if candidate == ActiveCard::Football {
                return self.football_current_live;
            }
            true
        })
    }

    pub fn cycle_mini_card(
        &mut self,
        media: &MediaEngineState,
        cfg: &EngineConfig,
        direction: i32,
        now_ms: u64,
    ) -> Option<ActiveCard> {
        const CYCLE_ORDER: [ActiveCard; 14] = [
            ActiveCard::Music,
            ActiveCard::Navigation,
            ActiveCard::Delivery,
            ActiveCard::Football,
            ActiveCard::Prayer,
            ActiveCard::Timer,
            ActiveCard::Focus,
            ActiveCard::Download,
            ActiveCard::Flashlight,
            ActiveCard::Steps,
            ActiveCard::Weather,
            ActiveCard::Compass,
            ActiveCard::SleepTimer,
            ActiveCard::Privacy,
        ];
        let mut pool: Vec<ActiveCard> = CYCLE_ORDER
            .into_iter()
            .filter(|&c| self.is_card_currently_active(c, media, cfg))
            .collect();

        if pool.len() < 2 {
            let mut try_add = |cond: bool, card: ActiveCard| {
                if cond && !self.is_suppressed(card) && !pool.contains(&card) {
                    pool.push(card);
                }
            };
            try_add(cfg.enable_weather_alerts, ActiveCard::Weather);
            try_add(cfg.enable_prayer_alerts, ActiveCard::Prayer);
            try_add(cfg.enable_steps_counter, ActiveCard::Steps);
            try_add(cfg.enable_football_scores, ActiveCard::Football);
            try_add(cfg.enable_delivery_alerts && self.delivery_active, ActiveCard::Delivery);
            try_add(cfg.enable_focus_timer, ActiveCard::Focus);
            try_add(cfg.enable_compass, ActiveCard::Compass);
            if media.has_active_track() && !pool.contains(&ActiveCard::Music) {
                pool.push(ActiveCard::Music);
            }
        }

        if pool.is_empty() {
            return None;
        }

        let from = self.primary_mini_card.unwrap_or(self.selected_card);
        let step = if direction >= 0 { 1isize } else { -1isize };
        let next_idx = match pool.iter().position(|&c| c == from) {
            Some(cur_idx) => {
                let len = pool.len() as isize;
                (((cur_idx as isize + step) % len + len) % len) as usize
            }
            None => {
                if step > 0 {
                    0
                } else {
                    pool.len() - 1
                }
            }
        };
        let next = pool[next_idx];
        self.unsuppress(next);
        match next {
            ActiveCard::Steps => self.steps_alert.activate(now_ms, 8_000),
            ActiveCard::Weather => self.weather_alert.activate(now_ms, 8_000),
            ActiveCard::Prayer => self.prayer_alert.activate(now_ms, 9_000),
            ActiveCard::Football => self.football_alert.activate(now_ms, 9_000),
            _ => {}
        }
        self.selected_card = next;
        self.activity_event_seq = self.activity_event_seq.saturating_add(1);
        Some(next)
    }

    pub fn expire_transients(&mut self, now_ms: u64) -> bool {
        let mut changed = false;
        changed |= self.battery_alert.expire_if_due(now_ms);
        changed |= self.volume_alert.expire_if_due(now_ms);
        changed |= self.ringer_alert.expire_if_due(now_ms);
        changed |= self.network_alert.expire_if_due(now_ms);
        changed |= self.notification_alert.expire_if_due(now_ms);
        changed |= self.bluetooth_alert.expire_if_due(now_ms);
        changed |= self.weather_alert.expire_if_due(now_ms);
        changed |= self.prayer_alert.expire_if_due(now_ms);
        changed |= self.football_alert.expire_if_due(now_ms);
        changed |= self.steps_alert.expire_if_due(now_ms);
        changed |= self.clock_alert.expire_if_due(now_ms);

        if self.download_active && self.download_expires_at_ms > 0 && now_ms >= self.download_expires_at_ms {
            self.download_active = false;
            self.download_expires_at_ms = 0;
            changed = true;
        }
        if self.morph_active && self.morph_expires_at_ms > 0 && now_ms >= self.morph_expires_at_ms {
            self.morph_active = false;
            self.morph_expires_at_ms = 0;
            changed = true;
        }
        changed
    }

    pub fn recompute_arbitration(
        &mut self,
        media: &MediaEngineState,
        cfg: &EngineConfig,
        is_landscape_hidden: bool,
        is_screen_on: bool,
        now_ms: u64,
    ) {
        let prev_secondary = self.secondary_mini_card;
        let primary = self.resolve_primary_mini_card(media, cfg);
        let secondary = self.resolve_secondary_mini_card(media, cfg, primary);

        if secondary.is_some() && prev_secondary != secondary && self.mode == CapsuleMode::Mini {
            self.liquid_split_seq = self.liquid_split_seq.saturating_add(1);
        }

        self.primary_mini_card = primary;
        self.secondary_mini_card = secondary;

        // If selected card is no longer active and not call, gracefully fall back to primary or Music
        if !self.is_card_currently_active(self.selected_card, media, cfg) {
            self.selected_card = primary.unwrap_or(ActiveCard::Music);
        }

        let has_renderable = primary.is_some();
        let has_urgent_interrupt = matches!(
            primary,
            Some(ActiveCard::Call)
                | Some(ActiveCard::Volume)
                | Some(ActiveCard::Ringer)
                | Some(ActiveCard::Network)
                | Some(ActiveCard::Battery)
                | Some(ActiveCard::Notification)
                | Some(ActiveCard::Bluetooth)
        );

        let keep_music_grace = self.mode != CapsuleMode::DismissedToNotification
            && media.has_active_track()
            && !media.is_current_track_dismissed()
            && now_ms < self.post_collapse_grace_until_ms;

        if !cfg.service_enabled || !is_screen_on || is_landscape_hidden {
            if self.mode != CapsuleMode::DismissedToNotification {
                self.mode = CapsuleMode::Hidden;
            }
            return;
        }

        if self.mode == CapsuleMode::DismissedToNotification {
            // Active incoming/ongoing call always breaks out of dismissed state
            if self.call.is_active && cfg.enable_call_alerts {
                self.mode = CapsuleMode::Mini;
            }
            return;
        }

        if self.mode == CapsuleMode::Expanded {
            // Auto-collapse when deadline expires and no ongoing call holds focus
            if self.auto_collapse_deadline_ms > 0
                && now_ms >= self.auto_collapse_deadline_ms
                && !self.call.is_active
            {
                self.mode = if has_renderable || cfg.show_when_idle {
                    CapsuleMode::Mini
                } else {
                    CapsuleMode::Hidden
                };
                self.auto_collapse_deadline_ms = 0;
            }
            return;
        }

        if has_renderable || cfg.show_when_idle || keep_music_grace || has_urgent_interrupt {
            self.mode = CapsuleMode::Mini;
        } else {
            self.mode = CapsuleMode::Hidden;
        }
    }
}
