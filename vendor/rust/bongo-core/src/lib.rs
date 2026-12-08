// Unified Bongo Core Engine shared across Android, Linux, macOS, and Windows.

pub extern crate riti;

use std::ffi::CString;
use std::os::raw::c_char;
use std::path::PathBuf;

pub use riti::keycodes;
use riti::config::Config;
use riti::context::RitiContext;
use riti::suggestion::Suggestion;

#[repr(u32)]
#[derive(Copy, Clone, Debug, PartialEq, Eq)]
pub enum TypingMode {
    PhoneticFirst = 0,
    Smart = 1,
    PhoneticOnly = 2,
}

#[repr(u32)]
#[derive(Copy, Clone, Debug, PartialEq, Eq)]
pub enum KeyboardLayout {
    AvroPhonetic = 0,
    National = 1,
    Borno = 2,
    Probhat = 3,
}

/// Convert a Unicode character codepoint to a riti virtual keycode.
pub fn keycode_for_char(ch: u32) -> u16 {
    match char::from_u32(ch) {
        Some('`') => riti::keycodes::VC_GRAVE,
        Some('~') => riti::keycodes::VC_TILDE,
        Some('1') => riti::keycodes::VC_1,
        Some('2') => riti::keycodes::VC_2,
        Some('3') => riti::keycodes::VC_3,
        Some('4') => riti::keycodes::VC_4,
        Some('5') => riti::keycodes::VC_5,
        Some('6') => riti::keycodes::VC_6,
        Some('7') => riti::keycodes::VC_7,
        Some('8') => riti::keycodes::VC_8,
        Some('9') => riti::keycodes::VC_9,
        Some('0') => riti::keycodes::VC_0,
        Some('!') => riti::keycodes::VC_EXCLAIM,
        Some('@') => riti::keycodes::VC_AT,
        Some('#') => riti::keycodes::VC_HASH,
        Some('$') => riti::keycodes::VC_DOLLAR,
        Some('%') => riti::keycodes::VC_PERCENT,
        Some('^') => riti::keycodes::VC_CIRCUM,
        Some('&') => riti::keycodes::VC_AMPERSAND,
        Some('*') => riti::keycodes::VC_ASTERISK,
        Some('(') => riti::keycodes::VC_PAREN_LEFT,
        Some(')') => riti::keycodes::VC_PAREN_RIGHT,
        Some('-') => riti::keycodes::VC_MINUS,
        Some('_') => riti::keycodes::VC_UNDERSCORE,
        Some('=') => riti::keycodes::VC_EQUALS,
        Some('+') => riti::keycodes::VC_PLUS,
        Some('a') => riti::keycodes::VC_A,
        Some('b') => riti::keycodes::VC_B,
        Some('c') => riti::keycodes::VC_C,
        Some('d') => riti::keycodes::VC_D,
        Some('e') => riti::keycodes::VC_E,
        Some('f') => riti::keycodes::VC_F,
        Some('g') => riti::keycodes::VC_G,
        Some('h') => riti::keycodes::VC_H,
        Some('i') => riti::keycodes::VC_I,
        Some('j') => riti::keycodes::VC_J,
        Some('k') => riti::keycodes::VC_K,
        Some('l') => riti::keycodes::VC_L,
        Some('m') => riti::keycodes::VC_M,
        Some('n') => riti::keycodes::VC_N,
        Some('o') => riti::keycodes::VC_O,
        Some('p') => riti::keycodes::VC_P,
        Some('q') => riti::keycodes::VC_Q,
        Some('r') => riti::keycodes::VC_R,
        Some('s') => riti::keycodes::VC_S,
        Some('t') => riti::keycodes::VC_T,
        Some('u') => riti::keycodes::VC_U,
        Some('v') => riti::keycodes::VC_V,
        Some('w') => riti::keycodes::VC_W,
        Some('x') => riti::keycodes::VC_X,
        Some('y') => riti::keycodes::VC_Y,
        Some('z') => riti::keycodes::VC_Z,
        Some('A') => riti::keycodes::VC_A_SHIFT,
        Some('B') => riti::keycodes::VC_B_SHIFT,
        Some('C') => riti::keycodes::VC_C_SHIFT,
        Some('D') => riti::keycodes::VC_D_SHIFT,
        Some('E') => riti::keycodes::VC_E_SHIFT,
        Some('F') => riti::keycodes::VC_F_SHIFT,
        Some('G') => riti::keycodes::VC_G_SHIFT,
        Some('H') => riti::keycodes::VC_H_SHIFT,
        Some('I') => riti::keycodes::VC_I_SHIFT,
        Some('J') => riti::keycodes::VC_J_SHIFT,
        Some('K') => riti::keycodes::VC_K_SHIFT,
        Some('L') => riti::keycodes::VC_L_SHIFT,
        Some('M') => riti::keycodes::VC_M_SHIFT,
        Some('N') => riti::keycodes::VC_N_SHIFT,
        Some('O') => riti::keycodes::VC_O_SHIFT,
        Some('P') => riti::keycodes::VC_P_SHIFT,
        Some('Q') => riti::keycodes::VC_Q_SHIFT,
        Some('R') => riti::keycodes::VC_R_SHIFT,
        Some('S') => riti::keycodes::VC_S_SHIFT,
        Some('T') => riti::keycodes::VC_T_SHIFT,
        Some('U') => riti::keycodes::VC_U_SHIFT,
        Some('V') => riti::keycodes::VC_V_SHIFT,
        Some('W') => riti::keycodes::VC_W_SHIFT,
        Some('X') => riti::keycodes::VC_X_SHIFT,
        Some('Y') => riti::keycodes::VC_Y_SHIFT,
        Some('Z') => riti::keycodes::VC_Z_SHIFT,
        Some('[') => riti::keycodes::VC_BRACKET_LEFT,
        Some(']') => riti::keycodes::VC_BRACKET_RIGHT,
        Some('\\') => riti::keycodes::VC_BACK_SLASH,
        Some('{') => riti::keycodes::VC_BRACE_LEFT,
        Some('}') => riti::keycodes::VC_BRACE_RIGHT,
        Some('|') => riti::keycodes::VC_BAR,
        Some(';') => riti::keycodes::VC_SEMICOLON,
        Some('\'') => riti::keycodes::VC_APOSTROPHE,
        Some(',') => riti::keycodes::VC_COMMA,
        Some('.') => riti::keycodes::VC_PERIOD,
        Some('/') => riti::keycodes::VC_SLASH,
        Some(':') => riti::keycodes::VC_COLON,
        Some('"') => riti::keycodes::VC_QUOTE,
        Some('<') => riti::keycodes::VC_LESS,
        Some('>') => riti::keycodes::VC_GREATER,
        Some('?') => riti::keycodes::VC_QUESTION,
        _ => 0,
    }
}

fn configure_fixed_layout(cfg: &mut Config, layout_name: &str) {
    cfg.set_layout_file_path(layout_name);
    cfg.set_fixed_automatic_vowel(true);
    cfg.set_fixed_old_kar_order(true);
    cfg.set_fixed_traditional_kar(true);
    cfg.set_fixed_old_reph(true);
    cfg.set_fixed_automatic_chandra(true);
    cfg.set_fixed_numpad(true);
    cfg.set_fixed_suggestion(false);
}

pub fn build_configs(
    mode: TypingMode,
    layout: KeyboardLayout,
    show_emoji: bool,
    user_dir: Option<&str>,
) -> (Config, Config) {
    let mut main_config = Config::default();
    let mut shadow_config = Config::default();

    match layout {
        KeyboardLayout::National => {
            configure_fixed_layout(&mut main_config, "national");
            configure_fixed_layout(&mut shadow_config, "national");
        }
        KeyboardLayout::Borno => {
            configure_fixed_layout(&mut main_config, "borno");
            configure_fixed_layout(&mut shadow_config, "borno");
        }
        KeyboardLayout::Probhat => {
            configure_fixed_layout(&mut main_config, "probhat");
            configure_fixed_layout(&mut shadow_config, "probhat");
        }
        KeyboardLayout::AvroPhonetic => {
            main_config.set_layout_file_path("avro_phonetic");
            main_config.set_phonetic_suggestion(mode != TypingMode::PhoneticOnly);
            main_config.set_include_emoji(show_emoji);

            shadow_config.set_layout_file_path("avro_phonetic");
            shadow_config.set_phonetic_suggestion(false);
            shadow_config.set_include_emoji(false);
        }
    }

    if let Some(dir) = user_dir {
        main_config.set_user_dir(dir);
        shadow_config.set_user_dir(dir);
    }

    (main_config, shadow_config)
}

pub struct BongoCoreEngine {
    main_ctx: RitiContext,
    shadow_ctx: Option<RitiContext>,
    main_config: Config,
    shadow_config: Config,
    pub mode: TypingMode,
    pub layout: KeyboardLayout,
    pub show_emoji: bool,
    pub current_phonetic: Option<String>,
    pub user_dir: Option<PathBuf>,
}

fn extract_top_text(s: &Suggestion) -> Option<String> {
    match s {
        Suggestion::Full { suggestions, .. } => suggestions.first().cloned(),
        Suggestion::Single { suggestion, .. } => {
            if suggestion.is_empty() {
                None
            } else {
                Some(suggestion.clone())
            }
        }
    }
}

impl BongoCoreEngine {
    pub fn new(user_dir: Option<PathBuf>) -> Self {
        let mode = TypingMode::PhoneticFirst;
        let layout = KeyboardLayout::AvroPhonetic;
        let show_emoji = true;
        let dir_str = user_dir.as_ref().and_then(|p| p.to_str());
        let (main_config, shadow_config) = build_configs(mode, layout, show_emoji, dir_str);
        let main_ctx = RitiContext::new_with_config(&main_config);
        let shadow_ctx = Some(RitiContext::new_with_config(&shadow_config));

        Self {
            main_ctx,
            shadow_ctx,
            main_config,
            shadow_config,
            mode,
            layout,
            show_emoji,
            current_phonetic: None,
            user_dir,
        }
    }

    fn reload_configs(&mut self, finish_session: bool) {
        let dir_str = self.user_dir.as_ref().and_then(|p| p.to_str());
        let (main_config, shadow_config) =
            build_configs(self.mode, self.layout, self.show_emoji, dir_str);
        self.main_config = main_config;
        self.shadow_config = shadow_config;
        self.main_ctx.update_engine(&self.main_config);
        if let Some(ref mut shadow) = self.shadow_ctx {
            shadow.update_engine(&self.shadow_config);
        }
        if finish_session {
            self.reset();
        }
    }

    pub fn set_layout(&mut self, layout_id: u32) {
        let new_layout = match layout_id {
            1 => KeyboardLayout::National,
            2 => KeyboardLayout::Borno,
            3 => KeyboardLayout::Probhat,
            _ => KeyboardLayout::AvroPhonetic,
        };
        if self.layout == new_layout {
            return;
        }
        self.layout = new_layout;
        self.reload_configs(true);
    }

    pub fn get_layout(&self) -> u32 {
        self.layout as u32
    }

    pub fn set_mode(&mut self, mode_id: u32) {
        let new_mode = match mode_id {
            1 => TypingMode::Smart,
            2 => TypingMode::PhoneticOnly,
            _ => TypingMode::PhoneticFirst,
        };
        if self.mode == new_mode {
            return;
        }
        self.mode = new_mode;
        self.reload_configs(true);
    }

    pub fn set_emoji(&mut self, enabled: bool) {
        if self.show_emoji == enabled {
            return;
        }
        self.show_emoji = enabled;
        self.reload_configs(false);
    }

    pub fn set_user_dir(&mut self, path: &str) {
        let p = PathBuf::from(path);
        let _ = std::fs::create_dir_all(&p);
        self.user_dir = Some(p);
        self.reload_configs(false);
    }

    pub fn has_session(&self) -> bool {
        self.main_ctx.ongoing_input_session()
    }

    pub fn feed_char(&mut self, ch: u32, modifier: u8, selection: u8) -> Option<Suggestion> {
        let keycode = keycode_for_char(ch);
        if keycode == 0 {
            return None;
        }
        let suggestion = self.main_ctx.get_suggestion_for_key(keycode, modifier, selection);
        if let Some(ref mut shadow) = self.shadow_ctx {
            let shadow_sugg = shadow.get_suggestion_for_key(keycode, modifier, 0);
            self.current_phonetic = extract_top_text(&shadow_sugg);
        }
        Some(suggestion)
    }

    pub fn backspace(&mut self, whole_word: bool) -> Suggestion {
        let suggestion = self.main_ctx.backspace_event(whole_word);
        if let Some(ref mut shadow) = self.shadow_ctx {
            let shadow_sugg = shadow.backspace_event(whole_word);
            self.current_phonetic = extract_top_text(&shadow_sugg);
        }
        suggestion
    }

    pub fn commit(&mut self, index: usize) {
        if self.mode == TypingMode::Smart {
            self.main_ctx.candidate_committed(index);
        }
        self.reset();
    }

    pub fn reset(&mut self) {
        self.main_ctx.finish_input_session();
        if let Some(ref mut shadow) = self.shadow_ctx {
            shadow.finish_input_session();
        }
        self.current_phonetic = None;
    }
}

pub fn suggestion_count(suggestion: *const Suggestion) -> usize {
    if suggestion.is_null() {
        return 0;
    }
    let s = unsafe { &*suggestion };
    match s {
        Suggestion::Full { suggestions, .. } => suggestions.len(),
        Suggestion::Single { suggestion, .. } => if suggestion.is_empty() { 0 } else { 1 },
    }
}

pub fn suggestion_get_candidate(suggestion: *const Suggestion, index: usize) -> *mut c_char {
    if suggestion.is_null() {
        return std::ptr::null_mut();
    }
    let s = unsafe { &*suggestion };
    let cand_str: Option<&str> = match s {
        Suggestion::Full { suggestions, .. } => suggestions.get(index).map(|x| x.as_str()),
        Suggestion::Single { suggestion, .. } => {
            if index == 0 && !suggestion.is_empty() {
                Some(suggestion.as_str())
            } else {
                None
            }
        }
    };
    if let Some(cand) = cand_str {
        if let Ok(c_str) = CString::new(cand) {
            return c_str.into_raw();
        }
    }
    std::ptr::null_mut()
}

pub fn suggestion_get_preview(suggestion: *const Suggestion) -> *mut c_char {
    if suggestion.is_null() {
        return std::ptr::null_mut();
    }
    let s = unsafe { &*suggestion };
    let cand_str: Option<&str> = match s {
        Suggestion::Full { suggestions, .. } => suggestions.first().map(|x| x.as_str()),
        Suggestion::Single { suggestion, .. } => {
            if !suggestion.is_empty() {
                Some(suggestion.as_str())
            } else {
                None
            }
        }
    };
    if let Some(txt) = cand_str {
        if let Ok(c_str) = CString::new(txt) {
            return c_str.into_raw();
        }
    }
    std::ptr::null_mut()
}

pub fn suggestion_free(suggestion: *mut Suggestion) {
    if !suggestion.is_null() {
        unsafe {
            drop(Box::from_raw(suggestion));
        }
    }
}

pub fn string_free(s: *mut c_char) {
    if !s.is_null() {
        unsafe {
            drop(CString::from_raw(s));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::ffi::CStr;

    fn collect_candidates(eng: &mut BongoCoreEngine, keys: &[char]) -> Vec<String> {
        let mut last: Option<Suggestion> = None;
        for ch in keys {
            last = eng.feed_char(*ch as u32, 0, 0);
        }
        let Some(s) = last else {
            return Vec::new();
        };
        let ptr = Box::into_raw(Box::new(s));
        let count = suggestion_count(ptr);
        let mut out = Vec::new();
        for idx in 0..count {
            let c_ptr = suggestion_get_candidate(ptr, idx);
            if !c_ptr.is_null() {
                let text = unsafe { CStr::from_ptr(c_ptr) }.to_string_lossy().into_owned();
                out.push(text);
                string_free(c_ptr);
            }
        }
        suggestion_free(ptr);
        out
    }

    #[test]
    fn shared_core_handles_avro_national_borno_and_probhat() {
        let mut eng = BongoCoreEngine::new(None);
        assert_eq!(eng.get_layout(), 0);
        let ami = collect_candidates(&mut eng, &['a', 'm', 'i']);
        assert!(ami.contains(&"আমি".to_string()), "ami={ami:?}");
        eng.commit(0);

        // National layout: d (ি) + j (ক) -> কি
        eng.set_layout(1);
        assert_eq!(eng.get_layout(), 1);
        let nat = collect_candidates(&mut eng, &['d', 'j']);
        assert_eq!(nat.first().map(String::as_str), Some("কি"));
        eng.commit(0);

        // Probhat layout: i (ি) + k (ক) -> কি
        eng.set_layout(3);
        assert_eq!(eng.get_layout(), 3);
        let prob = collect_candidates(&mut eng, &['i', 'k']);
        assert_eq!(prob.first().map(String::as_str), Some("কি"));
        eng.commit(0);
    }
}
