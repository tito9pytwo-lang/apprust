use std::collections::hash_map::DefaultHasher;
use std::hash::{Hash, Hasher};

#[repr(i32)]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PlaybackStatus {
    Stopped = 0,
    Paused = 1,
    Playing = 2,
}

#[derive(Debug, Clone)]
pub struct MediaEngineState {
    pub status: PlaybackStatus,
    pub package_name: String,
    pub app_name: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub track_fingerprint: u64,
    pub session_token_id: i64,
    pub duration_ms: i64,
    pub position_ms: i64,
    pub position_updated_at_ms: u64,
    pub playback_speed_milli: i32, // 1000 = 1.0x
    pub can_seek: bool,
    pub repeat_mode: i32,
    pub is_favorite: bool,
    pub track_epoch: u64,
    pub media_version: u64,
    pub dismissed_track_fingerprint: u64,
    pub dismissed_while_paused_or_playing: bool,
    pub last_event_ms: u64,
}

impl Default for MediaEngineState {
    fn default() -> Self {
        Self {
            status: PlaybackStatus::Stopped,
            package_name: String::new(),
            app_name: String::new(),
            title: String::new(),
            artist: String::new(),
            album: String::new(),
            track_fingerprint: 0,
            session_token_id: 0,
            duration_ms: 0,
            position_ms: 0,
            position_updated_at_ms: 0,
            playback_speed_milli: 1000,
            can_seek: false,
            repeat_mode: 0,
            is_favorite: false,
            track_epoch: 0,
            media_version: 0,
            dismissed_track_fingerprint: 0,
            dismissed_while_paused_or_playing: false,
            last_event_ms: 0,
        }
    }
}

impl MediaEngineState {
    pub fn is_playing(&self) -> bool {
        self.status == PlaybackStatus::Playing
    }

    pub fn has_active_track(&self) -> bool {
        self.status != PlaybackStatus::Stopped && !self.title.is_empty()
    }

    pub fn compute_fingerprint(pkg: &str, title: &str, artist: &str) -> u64 {
        let mut h = DefaultHasher::new();
        pkg.trim().to_lowercase().hash(&mut h);
        title.trim().to_lowercase().hash(&mut h);
        artist.trim().to_lowercase().hash(&mut h);
        h.finish()
    }

    pub fn estimated_position_ms(&self, now_ms: u64) -> i64 {
        if self.status != PlaybackStatus::Playing {
            return self.position_ms.max(0);
        }
        let elapsed_ms = now_ms.saturating_sub(self.position_updated_at_ms) as i64;
        let scaled = (elapsed_ms * (self.playback_speed_milli.max(100) as i64)) / 1000;
        let est = self.position_ms.saturating_add(scaled).max(0);
        if self.duration_ms > 0 {
            est.min(self.duration_ms)
        } else {
            est
        }
    }

    /// Registers or updates track metadata and playback state from real Android MediaSession.
    /// Returns `(changed_visible_state, track_changed)`.
    pub fn apply_session_update(
        &mut self,
        status: PlaybackStatus,
        package_name: &str,
        app_name: &str,
        title: &str,
        artist: &str,
        album: &str,
        session_token_id: i64,
        duration_ms: i64,
        position_ms: i64,
        playback_speed_milli: i32,
        can_seek: bool,
        repeat_mode: i32,
        is_favorite: bool,
        now_ms: u64,
    ) -> (bool, bool) {
        if status == PlaybackStatus::Stopped || title.trim().is_empty() {
            return (self.clear_session(now_ms), false);
        }

        // Ignore stale progress/state from an already-superseded session token when active session is Playing
        if self.status == PlaybackStatus::Playing
            && self.session_token_id != 0
            && session_token_id != 0
            && session_token_id != self.session_token_id
            && status != PlaybackStatus::Playing
        {
            return (false, false);
        }

        let new_fp = Self::compute_fingerprint(package_name, title, artist);
        let track_changed = self.track_fingerprint != 0 && new_fp != self.track_fingerprint;
        let first_track = self.track_fingerprint == 0 || self.status == PlaybackStatus::Stopped;

        if track_changed || first_track {
            self.track_epoch = self.track_epoch.saturating_add(1);
            // Clear dismiss suppression if a genuinely new track starts playing
            if new_fp != self.dismissed_track_fingerprint {
                self.dismissed_track_fingerprint = 0;
                self.dismissed_while_paused_or_playing = false;
            }
        }

        let status_changed = self.status != status;
        let metadata_changed = track_changed
            || first_track
            || self.package_name != package_name
            || self.album != album
            || self.duration_ms != duration_ms
            || self.can_seek != can_seek
            || self.repeat_mode != repeat_mode
            || self.is_favorite != is_favorite;

        let pos_delta = (position_ms - self.estimated_position_ms(now_ms)).abs();
        let significant_pos_jump = pos_delta > 900;

        self.status = status;
        self.package_name.clear();
        self.package_name.push_str(package_name);
        self.app_name.clear();
        self.app_name.push_str(app_name);
        self.title.clear();
        self.title.push_str(title);
        self.artist.clear();
        self.artist.push_str(artist);
        self.album.clear();
        self.album.push_str(album);
        self.track_fingerprint = new_fp;
        if session_token_id != 0 {
            self.session_token_id = session_token_id;
        }
        self.duration_ms = duration_ms.max(0);
        self.position_ms = position_ms.max(0);
        self.position_updated_at_ms = now_ms;
        self.playback_speed_milli = playback_speed_milli.clamp(250, 4000);
        self.can_seek = can_seek;
        self.repeat_mode = repeat_mode;
        self.is_favorite = is_favorite;
        self.last_event_ms = now_ms;

        if status_changed || metadata_changed || significant_pos_jump {
            self.media_version = self.media_version.saturating_add(1);
            (true, track_changed || first_track)
        } else {
            (false, false)
        }
    }

    pub fn apply_progress_tick(
        &mut self,
        position_ms: i64,
        duration_ms: i64,
        session_token_id: i64,
        now_ms: u64,
    ) -> bool {
        if self.status == PlaybackStatus::Stopped {
            return false;
        }
        if session_token_id != 0 && self.session_token_id != 0 && session_token_id != self.session_token_id {
            return false;
        }
        let clamped_dur = duration_ms.max(0);
        let clamped_pos = position_ms.max(0);
        let changed = (clamped_pos - self.position_ms).abs() >= 450 || clamped_dur != self.duration_ms;
        self.position_ms = clamped_pos;
        if clamped_dur > 0 {
            self.duration_ms = clamped_dur;
        }
        self.position_updated_at_ms = now_ms;
        self.last_event_ms = now_ms;
        if changed {
            self.media_version = self.media_version.saturating_add(1);
        }
        changed
    }

    pub fn set_playback_status(&mut self, status: PlaybackStatus, position_ms: i64, now_ms: u64) -> bool {
        if self.status == PlaybackStatus::Stopped && status != PlaybackStatus::Playing {
            return false;
        }
        if status == PlaybackStatus::Stopped {
            return self.clear_session(now_ms);
        }
        let prev = self.status;
        let frozen_pos = if position_ms < 0 && prev == PlaybackStatus::Playing && status == PlaybackStatus::Paused {
            self.estimated_position_ms(now_ms)
        } else {
            position_ms
        };
        self.status = status;
        if frozen_pos >= 0 {
            self.position_ms = frozen_pos;
            self.position_updated_at_ms = now_ms;
        }
        self.last_event_ms = now_ms;
        if prev != status {
            self.media_version = self.media_version.saturating_add(1);
            true
        } else {
            false
        }
    }

    pub fn clear_session(&mut self, now_ms: u64) -> bool {
        if self.status == PlaybackStatus::Stopped && self.title.is_empty() {
            return false;
        }
        self.status = PlaybackStatus::Stopped;
        self.package_name.clear();
        self.app_name.clear();
        self.title.clear();
        self.artist.clear();
        self.album.clear();
        self.track_fingerprint = 0;
        self.session_token_id = 0;
        self.duration_ms = 0;
        self.position_ms = 0;
        self.position_updated_at_ms = now_ms;
        self.can_seek = false;
        self.repeat_mode = 0;
        self.is_favorite = false;
        self.track_epoch = self.track_epoch.saturating_add(1);
        self.media_version = self.media_version.saturating_add(1);
        self.last_event_ms = now_ms;
        true
    }

    pub fn mark_dismissed_current_track(&mut self) {
        if self.track_fingerprint != 0 {
            self.dismissed_track_fingerprint = self.track_fingerprint;
            self.dismissed_while_paused_or_playing = true;
        }
    }

    pub fn clear_dismissed_track(&mut self) {
        self.dismissed_track_fingerprint = 0;
        self.dismissed_while_paused_or_playing = false;
    }

    pub fn is_current_track_dismissed(&self) -> bool {
        self.dismissed_while_paused_or_playing
            && self.track_fingerprint != 0
            && self.dismissed_track_fingerprint == self.track_fingerprint
    }
}
