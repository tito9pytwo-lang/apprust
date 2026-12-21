#[repr(i32)]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ServiceCoordinator {
    None = 0,
    Accessibility = 1,
    Overlay = 2,
}

impl ServiceCoordinator {
    pub fn from_i32(v: i32) -> Self {
        match v {
            1 => Self::Accessibility,
            2 => Self::Overlay,
            _ => Self::None,
        }
    }
}

#[derive(Debug, Clone)]
pub struct LifecycleState {
    pub app_in_foreground: bool,
    pub foreground_package: String,
    pub last_music_app_package: String,
    pub is_screen_on: bool,
    pub is_landscape: bool,
    pub active_coordinator: ServiceCoordinator,
    pub service_restart_count: u64,
    pub last_restart_ms: u64,
    pub last_foreground_change_ms: u64,
}

impl Default for LifecycleState {
    fn default() -> Self {
        Self {
            app_in_foreground: false,
            foreground_package: String::new(),
            last_music_app_package: String::new(),
            is_screen_on: true,
            is_landscape: false,
            active_coordinator: ServiceCoordinator::None,
            service_restart_count: 0,
            last_restart_ms: 0,
            last_foreground_change_ms: 0,
        }
    }
}

impl LifecycleState {
    pub fn on_app_foreground(&mut self, pkg: &str, now_ms: u64) {
        self.app_in_foreground = true;
        self.foreground_package.clear();
        self.foreground_package.push_str(pkg);
        self.last_foreground_change_ms = now_ms;
    }

    pub fn on_app_background(&mut self, now_ms: u64) {
        self.app_in_foreground = false;
        self.last_foreground_change_ms = now_ms;
    }

    pub fn on_service_restarted(&mut self, coordinator: ServiceCoordinator, now_ms: u64) {
        if coordinator != ServiceCoordinator::None {
            self.active_coordinator = coordinator;
        }
        self.service_restart_count = self.service_restart_count.saturating_add(1);
        self.last_restart_ms = now_ms;
    }

    pub fn elect_coordinator(&mut self, candidate: ServiceCoordinator, connected: bool) {
        if connected {
            // Accessibility service takes priority over fallback Overlay service when both exist
            if candidate == ServiceCoordinator::Accessibility
                || self.active_coordinator == ServiceCoordinator::None
            {
                self.active_coordinator = candidate;
            }
        } else if self.active_coordinator == candidate {
            self.active_coordinator = ServiceCoordinator::None;
        }
    }
}
