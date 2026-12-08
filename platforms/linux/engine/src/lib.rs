// Bongo Engine - Linux Input Method & Phonetic Service
// Thin C ABI wrapper delegating core logic to shared `bongo_core`.

extern crate bongo_core;
extern crate riti;

use std::os::raw::c_char;

pub use bongo_core::{keycodes, BongoCoreEngine as BongoLinuxEngine, KeyboardLayout, TypingMode};
use riti::suggestion::Suggestion;

fn get_default_linux_user_dir() -> std::path::PathBuf {
    if let Ok(dir) = std::env::var("BONGO_USER_DIR") {
        if !dir.is_empty() {
            let p = std::path::PathBuf::from(dir);
            let _ = std::fs::create_dir_all(&p);
            return p;
        }
    }
    if let Ok(config_home) = std::env::var("XDG_CONFIG_HOME") {
        let p = std::path::PathBuf::from(config_home).join("bongo");
        let _ = std::fs::create_dir_all(&p);
        p
    } else if let Ok(home) = std::env::var("HOME") {
        let p = std::path::PathBuf::from(home).join(".config").join("bongo");
        let _ = std::fs::create_dir_all(&p);
        p
    } else {
        std::path::PathBuf::from(".config/bongo")
    }
}

#[no_mangle]
pub extern "C" fn avro_keycode_for_char(ch: u32) -> u16 {
    bongo_core::keycode_for_char(ch)
}

#[no_mangle]
pub extern "C" fn bongo_engine_new() -> *mut BongoLinuxEngine {
    let user_dir = get_default_linux_user_dir();
    Box::into_raw(Box::new(BongoLinuxEngine::new(Some(user_dir))))
}

#[no_mangle]
pub extern "C" fn bongo_engine_free(engine: *mut BongoLinuxEngine) {
    if !engine.is_null() {
        unsafe { drop(Box::from_raw(engine)); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_layout(engine: *mut BongoLinuxEngine, layout: u32) {
    if !engine.is_null() {
        unsafe { (*engine).set_layout(layout); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_get_layout(engine: *mut BongoLinuxEngine) -> u32 {
    if engine.is_null() { return 0; }
    unsafe { (*engine).get_layout() }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_mode(engine: *mut BongoLinuxEngine, mode: u32) {
    if !engine.is_null() {
        unsafe { (*engine).set_mode(mode); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_emoji(engine: *mut BongoLinuxEngine, enabled: bool) {
    if !engine.is_null() {
        unsafe { (*engine).set_emoji(enabled); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_has_session(engine: *mut BongoLinuxEngine) -> bool {
    if engine.is_null() { return false; }
    unsafe { (*engine).has_session() }
}

#[no_mangle]
pub extern "C" fn bongo_engine_feed_char(
    engine: *mut BongoLinuxEngine,
    ch: u32,
    modifier: u8,
    selection: u8,
) -> *mut Suggestion {
    if engine.is_null() { return std::ptr::null_mut(); }
    match unsafe { (*engine).feed_char(ch, modifier, selection) } {
        Some(s) => Box::into_raw(Box::new(s)),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_backspace(
    engine: *mut BongoLinuxEngine,
    whole_word: bool,
) -> *mut Suggestion {
    if engine.is_null() { return std::ptr::null_mut(); }
    Box::into_raw(Box::new(unsafe { (*engine).backspace(whole_word) }))
}

#[no_mangle]
pub extern "C" fn bongo_engine_commit(engine: *mut BongoLinuxEngine, index: usize) {
    if !engine.is_null() {
        unsafe { (*engine).commit(index); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_reset(engine: *mut BongoLinuxEngine) {
    if !engine.is_null() {
        unsafe { (*engine).reset(); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_suggestion_count(suggestion: *const Suggestion) -> usize {
    bongo_core::suggestion_count(suggestion)
}

#[no_mangle]
pub extern "C" fn bongo_suggestion_get_candidate(
    suggestion: *const Suggestion,
    index: usize,
) -> *mut c_char {
    bongo_core::suggestion_get_candidate(suggestion, index)
}

#[no_mangle]
pub extern "C" fn bongo_suggestion_get_preview(suggestion: *const Suggestion) -> *mut c_char {
    bongo_core::suggestion_get_preview(suggestion)
}

#[no_mangle]
pub extern "C" fn bongo_suggestion_free(suggestion: *mut Suggestion) {
    bongo_core::suggestion_free(suggestion);
}

#[no_mangle]
pub extern "C" fn bongo_string_free(s: *mut c_char) {
    bongo_core::string_free(s);
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::ffi::CStr;

    fn options(engine: *mut BongoLinuxEngine, keys: &[char]) -> Vec<String> {
        let mut suggestion: *mut Suggestion = std::ptr::null_mut();
        for ch in keys {
            if !suggestion.is_null() {
                bongo_suggestion_free(suggestion);
            }
            suggestion = bongo_engine_feed_char(engine, *ch as u32, 0, 0);
        }

        let mut result = Vec::new();
        if !suggestion.is_null() {
            for index in 0..bongo_suggestion_count(suggestion) {
                let ptr = bongo_suggestion_get_candidate(suggestion, index);
                if !ptr.is_null() {
                    let text = unsafe { CStr::from_ptr(ptr) }.to_string_lossy().into_owned();
                    result.push(text);
                    bongo_string_free(ptr);
                }
            }
            bongo_suggestion_free(suggestion);
        }
        result
    }

    #[test]
    fn phonetic_only_returns_a_single_direct_transliteration() {
        let engine = bongo_engine_new();
        bongo_engine_set_mode(engine, 2);
        let candidates = options(engine, &['a', 'm', 'i']);
        assert_eq!(candidates, vec!["আমি"]);
        bongo_engine_free(engine);
    }

    #[test]
    fn phonetic_first_returns_dictionary_candidates() {
        let engine = bongo_engine_new();
        bongo_engine_set_mode(engine, 0);
        let candidates = options(engine, &['a', 'm', 'i']);
        assert!(candidates.len() > 1, "candidates: {candidates:?}");
        bongo_engine_free(engine);
    }

    #[test]
    fn emoji_setting_controls_emoji_candidates() {
        let engine = bongo_engine_new();
        bongo_engine_set_emoji(engine, true);
        let with_emoji = options(engine, &[':', ')']);
        assert!(with_emoji.iter().any(|c| c.contains('😃')), "candidates: {with_emoji:?}");

        bongo_engine_reset(engine);
        bongo_engine_set_emoji(engine, false);
        let without_emoji = options(engine, &[':', ')']);
        assert!(!without_emoji.iter().any(|c| c.contains('😃')), "candidates: {without_emoji:?}");
        bongo_engine_free(engine);
    }

    #[test]
    fn test_linux_engine_layout_switching() {
        let engine = bongo_engine_new();
        assert!(!engine.is_null());
        assert_eq!(bongo_engine_get_layout(engine), 0);

        bongo_engine_set_layout(engine, 1);
        assert_eq!(bongo_engine_get_layout(engine), 1);

        let sugg = bongo_engine_feed_char(engine, 'j' as u32, 0, 0);
        let preview_ptr = bongo_suggestion_get_preview(sugg);
        let preview = unsafe { CStr::from_ptr(preview_ptr).to_str().unwrap() };
        assert_eq!(preview, "ক");
        bongo_string_free(preview_ptr);
        bongo_suggestion_free(sugg);
        bongo_engine_commit(engine, 0);

        let sugg1 = bongo_engine_feed_char(engine, 'd' as u32, 0, 0);
        bongo_suggestion_free(sugg1);
        let sugg2 = bongo_engine_feed_char(engine, 'j' as u32, 0, 0);
        let preview_ptr = bongo_suggestion_get_preview(sugg2);
        let preview = unsafe { CStr::from_ptr(preview_ptr).to_str().unwrap() };
        assert_eq!(preview, "কি");
        bongo_string_free(preview_ptr);
        bongo_suggestion_free(sugg2);
        bongo_engine_commit(engine, 0);

        bongo_engine_set_layout(engine, 0);
        assert_eq!(bongo_engine_get_layout(engine), 0);

        let s1 = bongo_engine_feed_char(engine, 'a' as u32, 0, 0);
        bongo_suggestion_free(s1);
        let s2 = bongo_engine_feed_char(engine, 'm' as u32, 0, 0);
        bongo_suggestion_free(s2);
        let s3 = bongo_engine_feed_char(engine, 'i' as u32, 0, 0);
        let preview_ptr = bongo_suggestion_get_preview(s3);
        let preview = unsafe { CStr::from_ptr(preview_ptr).to_str().unwrap() };
        assert_eq!(preview, "আমি");
        bongo_string_free(preview_ptr);
        bongo_suggestion_free(s3);

        bongo_engine_free(engine);
    }
}
