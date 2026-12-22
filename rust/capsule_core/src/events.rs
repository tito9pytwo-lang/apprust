use std::collections::hash_map::DefaultHasher;
use std::hash::{Hash, Hasher};

#[repr(i32)]
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum EventType {
    // 17 Core Required Events
    MusicStarted = 1,
    MusicPaused = 2,
    MusicResumed = 3,
    MusicStopped = 4,
    TrackChanged = 5,
    PlaybackProgress = 6,
    NotificationReceived = 7,
    CallStarted = 8,
    CallEnded = 9,
    FlashlightEnabled = 10,
    FlashlightDisabled = 11,
    CapsuleExpanded = 12,
    CapsuleCollapsed = 13,
    CapsuleDismissed = 14,
    ServiceRestarted = 15,
    AppForeground = 16,
    AppBackground = 17,

    // Extended Domain Events (Full feature parity)
    BatteryUpdated = 18,
    NetworkUpdated = 19,
    VolumeUpdated = 20,
    RingerUpdated = 21,
    BluetoothUpdated = 22,
    TimerUpdated = 23,
    TimerCleared = 24,
    SleepTimerUpdated = 25,
    FocusUpdated = 26,
    WeatherUpdated = 27,
    PrayerUpdated = 28,
    FootballUpdated = 29,
    NavigationUpdated = 30,
    DeliveryUpdated = 31,
    PrivacyUpdated = 32,
    DownloadUpdated = 33,
    StepsUpdated = 34,
    CompassUpdated = 35,
    ClockUpdated = 36,
    CardSuppressed = 37,
    CardSelected = 38,
    MorphTriggered = 39,
    MorphCleared = 40,
    CapsuleRestored = 41,
    ScreenOrientationChanged = 42,
    ActiveCoordinatorChanged = 43,
}

impl EventType {
    pub fn from_i32(v: i32) -> Option<Self> {
        match v {
            1 => Some(Self::MusicStarted),
            2 => Some(Self::MusicPaused),
            3 => Some(Self::MusicResumed),
            4 => Some(Self::MusicStopped),
            5 => Some(Self::TrackChanged),
            6 => Some(Self::PlaybackProgress),
            7 => Some(Self::NotificationReceived),
            8 => Some(Self::CallStarted),
            9 => Some(Self::CallEnded),
            10 => Some(Self::FlashlightEnabled),
            11 => Some(Self::FlashlightDisabled),
            12 => Some(Self::CapsuleExpanded),
            13 => Some(Self::CapsuleCollapsed),
            14 => Some(Self::CapsuleDismissed),
            15 => Some(Self::ServiceRestarted),
            16 => Some(Self::AppForeground),
            17 => Some(Self::AppBackground),
            18 => Some(Self::BatteryUpdated),
            19 => Some(Self::NetworkUpdated),
            20 => Some(Self::VolumeUpdated),
            21 => Some(Self::RingerUpdated),
            22 => Some(Self::BluetoothUpdated),
            23 => Some(Self::TimerUpdated),
            24 => Some(Self::TimerCleared),
            25 => Some(Self::SleepTimerUpdated),
            26 => Some(Self::FocusUpdated),
            27 => Some(Self::WeatherUpdated),
            28 => Some(Self::PrayerUpdated),
            29 => Some(Self::FootballUpdated),
            30 => Some(Self::NavigationUpdated),
            31 => Some(Self::DeliveryUpdated),
            32 => Some(Self::PrivacyUpdated),
            33 => Some(Self::DownloadUpdated),
            34 => Some(Self::StepsUpdated),
            35 => Some(Self::CompassUpdated),
            36 => Some(Self::ClockUpdated),
            37 => Some(Self::CardSuppressed),
            38 => Some(Self::CardSelected),
            39 => Some(Self::MorphTriggered),
            40 => Some(Self::MorphCleared),
            41 => Some(Self::CapsuleRestored),
            42 => Some(Self::ScreenOrientationChanged),
            43 => Some(Self::ActiveCoordinatorChanged),
            _ => None,
        }
    }

    pub fn default_priority(self) -> EventPriority {
        match self {
            Self::CallStarted | Self::CallEnded | Self::ServiceRestarted => EventPriority::Critical,
            Self::MusicStarted
            | Self::MusicResumed
            | Self::TrackChanged
            | Self::CapsuleExpanded
            | Self::CapsuleCollapsed
            | Self::CapsuleDismissed
            | Self::CapsuleRestored
            | Self::FlashlightEnabled
            | Self::FlashlightDisabled
            | Self::NavigationUpdated
            | Self::TimerUpdated
            | Self::TimerCleared
            | Self::PrivacyUpdated
            | Self::MorphTriggered
            | Self::ActiveCoordinatorChanged => EventPriority::High,
            Self::PlaybackProgress
            | Self::StepsUpdated
            | Self::CompassUpdated
            | Self::ClockUpdated => EventPriority::Low,
            _ => EventPriority::Normal,
        }
    }

    pub fn domain(self) -> EventDomain {
        match self {
            Self::MusicStarted
            | Self::MusicPaused
            | Self::MusicResumed
            | Self::MusicStopped
            | Self::TrackChanged
            | Self::PlaybackProgress => EventDomain::Media,
            Self::CallStarted | Self::CallEnded => EventDomain::Call,
            Self::FlashlightEnabled | Self::FlashlightDisabled => EventDomain::Flashlight,
            Self::NotificationReceived => EventDomain::Notification,
            Self::CapsuleExpanded
            | Self::CapsuleCollapsed
            | Self::CapsuleDismissed
            | Self::CapsuleRestored
            | Self::CardSuppressed
            | Self::CardSelected => EventDomain::CapsuleUi,
            Self::ServiceRestarted
            | Self::AppForeground
            | Self::AppBackground
            | Self::ScreenOrientationChanged
            | Self::ActiveCoordinatorChanged => EventDomain::Lifecycle,
            Self::BatteryUpdated => EventDomain::Battery,
            Self::NetworkUpdated => EventDomain::Network,
            Self::VolumeUpdated => EventDomain::Volume,
            Self::RingerUpdated => EventDomain::Ringer,
            Self::BluetoothUpdated => EventDomain::Bluetooth,
            Self::TimerUpdated | Self::TimerCleared => EventDomain::Timer,
            Self::SleepTimerUpdated => EventDomain::SleepTimer,
            Self::FocusUpdated => EventDomain::Focus,
            Self::WeatherUpdated => EventDomain::Weather,
            Self::PrayerUpdated => EventDomain::Prayer,
            Self::FootballUpdated => EventDomain::Football,
            Self::NavigationUpdated => EventDomain::Navigation,
            Self::DeliveryUpdated => EventDomain::Delivery,
            Self::PrivacyUpdated => EventDomain::Privacy,
            Self::DownloadUpdated => EventDomain::Download,
            Self::StepsUpdated => EventDomain::Steps,
            Self::CompassUpdated => EventDomain::Compass,
            Self::ClockUpdated => EventDomain::Clock,
            Self::MorphTriggered | Self::MorphCleared => EventDomain::Morph,
        }
    }

    pub fn dedup_window_ms(self) -> u64 {
        match self {
            Self::PlaybackProgress => 140,
            Self::VolumeUpdated | Self::BatteryUpdated | Self::CompassUpdated => 80,
            Self::NotificationReceived => 350,
            Self::TrackChanged | Self::MusicStarted | Self::MusicPaused | Self::MusicResumed => 120,
            Self::AppForeground | Self::AppBackground => 100,
            Self::CapsuleExpanded | Self::CapsuleCollapsed | Self::CapsuleDismissed => 90,
            _ => 60,
        }
    }
}

#[repr(i32)]
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub enum EventPriority {
    Low = 1,
    Normal = 2,
    High = 3,
    Critical = 4,
}

impl EventPriority {
    pub fn from_i32(v: i32, fallback: EventPriority) -> Self {
        match v {
            1 => Self::Low,
            2 => Self::Normal,
            3 => Self::High,
            4 => Self::Critical,
            _ => fallback,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum EventDomain {
    Media,
    Call,
    Flashlight,
    Notification,
    CapsuleUi,
    Lifecycle,
    Battery,
    Network,
    Volume,
    Ringer,
    Bluetooth,
    Timer,
    SleepTimer,
    Focus,
    Weather,
    Prayer,
    Football,
    Navigation,
    Delivery,
    Privacy,
    Download,
    Steps,
    Compass,
    Clock,
    Morph,
}

#[derive(Debug, Clone)]
pub struct EngineEvent {
    pub event_type: EventType,
    pub priority: EventPriority,
    pub timestamp_ms: u64,
    pub source_seq: u64,
    pub generation: u64,
    pub arg0: i64,
    pub arg1: i64,
    pub arg2: i64,
    pub flag_bits: i32,
    pub str_a: String,
    pub str_b: String,
    pub str_c: String,
    pub str_d: String,
}

impl EngineEvent {
    pub fn dedup_fingerprint(&self) -> u64 {
        let mut h = DefaultHasher::new();
        (self.event_type as i32).hash(&mut h);
        match self.event_type {
            EventType::PlaybackProgress => {
                // Bucket progress in 250ms steps so redundant rapid slider/ticker duplicates collapse
                (self.arg0 / 250).hash(&mut h);
                self.arg1.hash(&mut h);
                self.flag_bits.hash(&mut h);
                self.str_a.hash(&mut h);
            }
            EventType::NotificationReceived => {
                self.str_a.hash(&mut h);
                self.str_b.hash(&mut h);
                self.str_c.hash(&mut h);
            }
            EventType::TrackChanged
            | EventType::MusicStarted
            | EventType::MusicPaused
            | EventType::MusicResumed
            | EventType::MusicStopped => {
                self.flag_bits.hash(&mut h);
                self.str_a.hash(&mut h);
                self.str_b.hash(&mut h);
                self.str_c.hash(&mut h);
            }
            _ => {
                self.arg0.hash(&mut h);
                self.arg1.hash(&mut h);
                self.arg2.hash(&mut h);
                self.flag_bits.hash(&mut h);
                self.str_a.hash(&mut h);
                self.str_b.hash(&mut h);
            }
        }
        h.finish()
    }
}
