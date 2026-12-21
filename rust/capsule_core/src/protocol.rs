use crate::animation::AnimationEngineState;
use crate::lifecycle::LifecycleState;
use crate::media::MediaEngineState;
use crate::queue::EventQueue;
use crate::recovery::RecoveryManager;
use crate::state::{ActiveCard, CapsuleDomainState, EngineConfig};

pub const CONFIG_ARRAY_LEN: usize = 32;
pub const SNAPSHOT_ARRAY_LEN: usize = 36;
pub const DIAGNOSTICS_ARRAY_LEN: usize = 12;

pub fn decode_config(arr: &[i64]) -> EngineConfig {
    let mut cfg = EngineConfig::default();
    if arr.len() < CONFIG_ARRAY_LEN {
        return cfg;
    }
    cfg.service_enabled = arr[0] != 0;
    cfg.show_when_idle = arr[1] != 0;
    cfg.hide_in_landscape = arr[2] != 0;
    cfg.enable_dual_capsule = arr[3] != 0;
    cfg.auto_collapse_seconds = arr[4] as i32;
    cfg.aura_animation_index = arr[5] as i32;
    cfg.open_animation_index = arr[6] as i32;
    cfg.visualizer_style_index = arr[7] as i32;
    cfg.enable_battery_alerts = arr[8] != 0;
    cfg.enable_call_alerts = arr[9] != 0;
    cfg.enable_timer = arr[10] != 0;
    cfg.enable_notifications = arr[11] != 0;
    cfg.enable_bluetooth_alerts = arr[12] != 0;
    cfg.enable_flashlight_alert = arr[13] != 0;
    cfg.enable_ringer_alerts = arr[14] != 0;
    cfg.enable_download_progress = arr[15] != 0;
    cfg.enable_navigation_alerts = arr[16] != 0;
    cfg.enable_privacy_alerts = arr[17] != 0;
    cfg.enable_network_alerts = arr[18] != 0;
    cfg.enable_volume_alerts = arr[19] != 0;
    cfg.enable_steps_counter = arr[20] != 0;
    cfg.pin_steps = arr[21] != 0;
    cfg.enable_weather_alerts = arr[22] != 0;
    cfg.pin_weather = arr[23] != 0;
    cfg.enable_compass = arr[24] != 0;
    cfg.enable_focus_timer = arr[25] != 0;
    cfg.enable_delivery_alerts = arr[26] != 0;
    cfg.enable_football_scores = arr[27] != 0;
    cfg.pin_football = arr[28] != 0;
    cfg.enable_prayer_alerts = arr[29] != 0;
    cfg.pin_prayer = arr[30] != 0;
    cfg.enable_goal_burst = arr[31] != 0;
    cfg
}

pub fn encode_snapshot(
    state_version: u64,
    domain: &CapsuleDomainState,
    media: &MediaEngineState,
    anim: &AnimationEngineState,
    lifecycle: &LifecycleState,
    now_ms: u64,
) -> [i64; SNAPSHOT_ARRAY_LEN] {
    let mut out = [0i64; SNAPSHOT_ARRAY_LEN];
    out[0] = state_version as i64;
    out[1] = domain.mode as i64;
    out[2] = domain
        .primary_mini_card
        .map(|c| c as i64)
        .unwrap_or(-1);
    out[3] = domain
        .secondary_mini_card
        .map(|c| c as i64)
        .unwrap_or(-1);
    out[4] = domain.selected_card as i64;
    out[5] = domain.expanded_tab as i64;
    out[6] = domain.suppressed_mask as i64;
    out[7] = domain.activity_event_seq as i64;

    // Media fields
    out[8] = media.status as i64;
    out[9] = media.track_epoch as i64;
    out[10] = media.media_version as i64;
    out[11] = media.estimated_position_ms(now_ms);
    out[12] = media.duration_ms;
    out[13] = if media.is_current_track_dismissed() { 1 } else { 0 };

    // Animation driver fields
    out[14] = if anim.capsule_visible { 1 } else { 0 };
    out[15] = if anim.is_expanded { 1 } else { 0 };
    out[16] = if anim.is_vibrant { 1 } else { 0 };
    out[17] = if anim.should_run_aura_ticker { 1 } else { 0 };
    out[18] = if anim.should_run_waveform_ticker { 1 } else { 0 };
    out[19] = anim.open_anim_style as i64;
    out[20] = anim.aura_style as i64;
    out[21] = anim.visualizer_style as i64;
    out[22] = domain.morph_impact_seq as i64;
    out[23] = domain.goal_burst_seq as i64;
    out[24] = domain.liquid_split_seq as i64;
    out[25] = domain.volume_pulse_seq as i64;
    out[26] = if domain.morph_active { 1 } else { 0 };

    // Lifecycle & Call/Flashlight quick flags
    out[27] = lifecycle.active_coordinator as i64;
    out[28] = if lifecycle.app_in_foreground { 1 } else { 0 };
    out[29] = if lifecycle.is_screen_on { 1 } else { 0 };
    out[30] = if lifecycle.is_landscape { 1 } else { 0 };
    out[31] = if domain.call.is_active { 1 } else { 0 };
    out[32] = domain.call.phase as i64;
    out[33] = if domain.flashlight_on { 1 } else { 0 };

    // Transient alert active bitmask
    let mut alert_mask: i64 = 0;
    if domain.battery_alert.active { alert_mask |= ActiveCard::Battery.bit() as i64; }
    if domain.volume_alert.active { alert_mask |= ActiveCard::Volume.bit() as i64; }
    if domain.ringer_alert.active { alert_mask |= ActiveCard::Ringer.bit() as i64; }
    if domain.network_alert.active { alert_mask |= ActiveCard::Network.bit() as i64; }
    if domain.notification_alert.active { alert_mask |= ActiveCard::Notification.bit() as i64; }
    if domain.bluetooth_alert.active { alert_mask |= ActiveCard::Bluetooth.bit() as i64; }
    if domain.weather_alert.active { alert_mask |= ActiveCard::Weather.bit() as i64; }
    if domain.prayer_alert.active { alert_mask |= ActiveCard::Prayer.bit() as i64; }
    if domain.football_alert.active { alert_mask |= ActiveCard::Football.bit() as i64; }
    if domain.steps_alert.active { alert_mask |= ActiveCard::Steps.bit() as i64; }
    if domain.clock_alert.active { alert_mask |= ActiveCard::Clock.bit() as i64; }
    out[34] = alert_mask;
    out[35] = lifecycle.service_restart_count as i64;
    out
}

pub fn encode_diagnostics(
    state_version: u64,
    queue: &EventQueue,
    media: &MediaEngineState,
    lifecycle: &LifecycleState,
    recovery: &RecoveryManager,
) -> [i64; DIAGNOSTICS_ARRAY_LEN] {
    [
        state_version as i64,
        queue.total_enqueued as i64,
        queue.deduplicated_count as i64,
        queue.out_of_order_dropped as i64,
        queue.cancelled_count as i64,
        queue.len() as i64,
        media.media_version as i64,
        media.track_epoch as i64,
        lifecycle.service_restart_count as i64,
        recovery.recovery_count as i64,
        lifecycle.active_coordinator as i64,
        0,
    ]
}
