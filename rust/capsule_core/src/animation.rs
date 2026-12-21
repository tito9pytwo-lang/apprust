use crate::media::MediaEngineState;
use crate::state::{ActiveCard, CapsuleDomainState, CapsuleMode, EngineConfig};

#[derive(Debug, Default, Clone, Copy, PartialEq, Eq)]
pub struct AnimationEngineState {
    pub capsule_visible: bool,
    pub is_expanded: bool,
    pub is_vibrant: bool,
    pub should_run_aura_ticker: bool,
    pub should_run_waveform_ticker: bool,
    pub open_anim_style: i32,
    pub aura_style: i32,
    pub visualizer_style: i32,
    pub dual_pill_active: bool,
    pub morph_active: bool,
}

impl AnimationEngineState {
    pub fn compute(
        domain: &CapsuleDomainState,
        media: &MediaEngineState,
        cfg: &EngineConfig,
        is_screen_on: bool,
        is_landscape_hidden: bool,
    ) -> Self {
        let visible = cfg.service_enabled
            && is_screen_on
            && !is_landscape_hidden
            && matches!(domain.mode, CapsuleMode::Mini | CapsuleMode::Expanded);

        let is_expanded = domain.mode == CapsuleMode::Expanded;
        let is_vibrant = media.is_playing()
            || domain.battery_charging
            || domain.call.is_active
            || domain.navigation_active
            || domain.delivery_active
            || domain.timer_active
            || domain.download_active
            || domain.privacy_active
            || domain.focus_running
            || domain.weather_alert.active
            || domain.prayer_pre_adhan
            || domain.football_alert.active
            || domain.football_has_live;

        // Only run infinite aura animation when visible AND aura style is non-static (1..=4) AND (vibrant or morphing)
        let should_run_aura_ticker = visible
            && (1..=4).contains(&cfg.aura_animation_index)
            && (is_vibrant || domain.morph_active);

        // Only drive waveform frames when capsule is visible, music is actively playing, and music card is relevant
        let music_visible_in_capsule = domain.primary_mini_card == Some(ActiveCard::Music)
            || domain.secondary_mini_card == Some(ActiveCard::Music)
            || (is_expanded && domain.expanded_tab == ActiveCard::Music);
        let should_run_waveform_ticker =
            visible && media.is_playing() && music_visible_in_capsule;

        let dual_pill_active =
            visible && !is_expanded && cfg.enable_dual_capsule && domain.secondary_mini_card.is_some();

        Self {
            capsule_visible: visible,
            is_expanded,
            is_vibrant,
            should_run_aura_ticker,
            should_run_waveform_ticker,
            open_anim_style: cfg.open_animation_index.clamp(0, 4),
            aura_style: cfg.aura_animation_index.clamp(0, 4),
            visualizer_style: cfg.visualizer_style_index.clamp(0, 4),
            dual_pill_active,
            morph_active: domain.morph_active,
        }
    }
}
