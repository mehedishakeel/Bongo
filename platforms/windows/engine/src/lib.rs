// Bongo Engine - Windows Input Method and Phonetic Service
// Thin C ABI wrapper delegating core logic to shared `bongo_core`.

extern crate bongo_core;
extern crate riti;

use std::ffi::CStr;
use std::os::raw::c_char;

pub use bongo_core::{keycodes, BongoCoreEngine as BongoWindowsEngine, KeyboardLayout, TypingMode};
use riti::suggestion::Suggestion;

fn get_default_windows_user_dir() -> std::path::PathBuf {
    if let Ok(dir) = std::env::var("BONGO_USER_DIR") {
        if !dir.is_empty() {
            let p = std::path::PathBuf::from(dir);
            let _ = std::fs::create_dir_all(&p);
            return p;
        }
    }
    if let Ok(appdata) = std::env::var("APPDATA") {
        let p = std::path::PathBuf::from(appdata).join("Bongo");
        let _ = std::fs::create_dir_all(&p);
        p
    } else if let Ok(home) = std::env::var("USERPROFILE") {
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
pub extern "C" fn bongo_engine_new() -> *mut BongoWindowsEngine {
    let user_dir = get_default_windows_user_dir();
    Box::into_raw(Box::new(BongoWindowsEngine::new(Some(user_dir))))
}

#[no_mangle]
pub extern "C" fn bongo_engine_free(engine: *mut BongoWindowsEngine) {
    if !engine.is_null() {
        unsafe { drop(Box::from_raw(engine)); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_layout(engine: *mut BongoWindowsEngine, layout: u32) {
    if !engine.is_null() {
        unsafe { (*engine).set_layout(layout); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_user_dir(engine: *mut BongoWindowsEngine, path: *const c_char) {
    if engine.is_null() || path.is_null() { return; }
    if let Ok(s) = unsafe { CStr::from_ptr(path) }.to_str() {
        unsafe { (*engine).set_user_dir(s); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_get_layout(engine: *mut BongoWindowsEngine) -> u32 {
    if engine.is_null() { return 0; }
    unsafe { (*engine).get_layout() }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_mode(engine: *mut BongoWindowsEngine, mode: u32) {
    if !engine.is_null() {
        unsafe { (*engine).set_mode(mode); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_emoji(engine: *mut BongoWindowsEngine, enabled: bool) {
    if !engine.is_null() {
        unsafe { (*engine).set_emoji(enabled); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_has_session(engine: *mut BongoWindowsEngine) -> bool {
    if engine.is_null() { return false; }
    unsafe { (*engine).has_session() }
}

#[no_mangle]
pub extern "C" fn bongo_engine_feed_char(
    engine: *mut BongoWindowsEngine,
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
    engine: *mut BongoWindowsEngine,
    whole_word: bool,
) -> *mut Suggestion {
    if engine.is_null() { return std::ptr::null_mut(); }
    Box::into_raw(Box::new(unsafe { (*engine).backspace(whole_word) }))
}

#[no_mangle]
pub extern "C" fn bongo_engine_commit(engine: *mut BongoWindowsEngine, index: usize) {
    if !engine.is_null() {
        unsafe { (*engine).commit(index); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_reset(engine: *mut BongoWindowsEngine) {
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

    #[test]
    fn test_windows_engine_layout_switching() {
        let engine = bongo_engine_new();
        assert!(!engine.is_null());
        assert_eq!(bongo_engine_get_layout(engine), 0);

        bongo_engine_set_layout(engine, 1);
        assert_eq!(bongo_engine_get_layout(engine), 1);

        let sugg = bongo_engine_feed_char(engine, 'j' as u32, 0, 0);
        assert!(!sugg.is_null());
        let preview_ptr = bongo_suggestion_get_preview(sugg);
        let preview = unsafe { CStr::from_ptr(preview_ptr).to_str().unwrap() };
        assert_eq!(preview, "ক");
        bongo_string_free(preview_ptr);
        bongo_suggestion_free(sugg);

        bongo_engine_commit(engine, 0);
        bongo_engine_free(engine);
    }
}
