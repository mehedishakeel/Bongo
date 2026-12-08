// Bongo Engine - Android Input Method & Phonetic Service
// Thin C ABI & JNI wrapper delegating core logic to shared `bongo_core`.

extern crate bongo_core;
extern crate libc;
extern crate riti;

use std::ffi::{CStr, CString};
use std::os::raw::c_char;

pub use bongo_core::{keycodes, BongoCoreEngine as BongoAndroidEngine, KeyboardLayout, TypingMode};
use riti::suggestion::Suggestion;

#[no_mangle]
pub extern "C" fn avro_keycode_for_char(ch: u32) -> u16 {
    bongo_core::keycode_for_char(ch)
}

#[no_mangle]
pub extern "C" fn bongo_engine_new() -> *mut BongoAndroidEngine {
    Box::into_raw(Box::new(BongoAndroidEngine::new(None)))
}

#[no_mangle]
pub extern "C" fn bongo_engine_free(engine: *mut BongoAndroidEngine) {
    if !engine.is_null() {
        unsafe { drop(Box::from_raw(engine)); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_layout(engine: *mut BongoAndroidEngine, layout: u32) {
    if !engine.is_null() {
        unsafe { (*engine).set_layout(layout); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_get_layout(engine: *mut BongoAndroidEngine) -> u32 {
    if engine.is_null() { return 0; }
    unsafe { (*engine).get_layout() }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_mode(engine: *mut BongoAndroidEngine, mode: u32) {
    if !engine.is_null() {
        unsafe { (*engine).set_mode(mode); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_set_emoji(engine: *mut BongoAndroidEngine, enabled: bool) {
    if !engine.is_null() {
        unsafe { (*engine).set_emoji(enabled); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_has_session(engine: *mut BongoAndroidEngine) -> bool {
    if engine.is_null() { return false; }
    unsafe { (*engine).has_session() }
}

#[no_mangle]
pub extern "C" fn bongo_engine_feed_char(
    engine: *mut BongoAndroidEngine,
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
    engine: *mut BongoAndroidEngine,
    whole_word: bool,
) -> *mut Suggestion {
    if engine.is_null() { return std::ptr::null_mut(); }
    Box::into_raw(Box::new(unsafe { (*engine).backspace(whole_word) }))
}

#[no_mangle]
pub extern "C" fn bongo_engine_commit(engine: *mut BongoAndroidEngine, index: usize) {
    if !engine.is_null() {
        unsafe { (*engine).commit(index); }
    }
}

#[no_mangle]
pub extern "C" fn bongo_engine_reset(engine: *mut BongoAndroidEngine) {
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

// ============================================================================
// MARK: - JNI Exports for Android (app.getbongo.ime.engine.BongoNative)
// ============================================================================

pub type JNIEnv = *mut *const *const std::ffi::c_void;
pub type JObject = *mut std::ffi::c_void;
pub type JClass = *mut std::ffi::c_void;
pub type JString = *mut std::ffi::c_void;

unsafe fn jni_new_string(env: JNIEnv, s: &str) -> JString {
    if let Ok(c_str) = CString::new(s) {
        let vtable = *env;
        // JNI function slot 167 is NewStringUTF(JNIEnv*, const char*)
        let fn_ptr = *vtable.add(167);
        let new_string_utf: unsafe extern "system" fn(JNIEnv, *const c_char) -> JString =
            std::mem::transmute(fn_ptr);
        new_string_utf(env, c_str.as_ptr())
    } else {
        std::ptr::null_mut()
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_engineNew(
    _env: JNIEnv,
    _class: JClass,
) -> i64 {
    bongo_engine_new() as i64
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_engineFree(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
) {
    if ptr != 0 {
        bongo_engine_free(ptr as *mut BongoAndroidEngine);
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_engineSetMode(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
    mode: i32,
) {
    if ptr != 0 {
        bongo_engine_set_mode(ptr as *mut BongoAndroidEngine, mode as u32);
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_engineSetEmoji(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
    enabled: u8,
) {
    if ptr != 0 {
        bongo_engine_set_emoji(ptr as *mut BongoAndroidEngine, enabled != 0);
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_engineHasSession(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
) -> u8 {
    if bongo_engine_has_session(ptr as *mut BongoAndroidEngine) { 1 } else { 0 }
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_engineFeedChar(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
    ch: i32,
    modifier: u8,
    selection: u8,
) -> i64 {
    if ptr == 0 { return 0; }
    bongo_engine_feed_char(ptr as *mut BongoAndroidEngine, ch as u32, modifier, selection) as i64
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_engineBackspace(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
    whole_word: u8,
) -> i64 {
    if ptr == 0 { return 0; }
    bongo_engine_backspace(ptr as *mut BongoAndroidEngine, whole_word != 0) as i64
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_engineCommit(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
    index: i64,
) {
    if ptr != 0 {
        bongo_engine_commit(ptr as *mut BongoAndroidEngine, index as usize);
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_engineReset(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
) {
    if ptr != 0 {
        bongo_engine_reset(ptr as *mut BongoAndroidEngine);
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_suggestionCount(
    _env: JNIEnv,
    _class: JClass,
    sugg_ptr: i64,
) -> i64 {
    if sugg_ptr == 0 { return 0; }
    bongo_suggestion_count(sugg_ptr as *const Suggestion) as i64
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_suggestionGetCandidate(
    env: JNIEnv,
    _class: JClass,
    sugg_ptr: i64,
    index: i64,
) -> JString {
    if sugg_ptr == 0 { return std::ptr::null_mut(); }
    let c_ptr = bongo_suggestion_get_candidate(sugg_ptr as *const Suggestion, index as usize);
    if !c_ptr.is_null() {
        let rust_str = CStr::from_ptr(c_ptr).to_str().unwrap_or("");
        let j_str = jni_new_string(env, rust_str);
        bongo_string_free(c_ptr);
        return j_str;
    }
    std::ptr::null_mut()
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_suggestionGetPreview(
    env: JNIEnv,
    _class: JClass,
    sugg_ptr: i64,
) -> JString {
    if sugg_ptr == 0 { return std::ptr::null_mut(); }
    let c_ptr = bongo_suggestion_get_preview(sugg_ptr as *const Suggestion);
    if !c_ptr.is_null() {
        let rust_str = CStr::from_ptr(c_ptr).to_str().unwrap_or("");
        let j_str = jni_new_string(env, rust_str);
        bongo_string_free(c_ptr);
        return j_str;
    }
    std::ptr::null_mut()
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_suggestionFree(
    _env: JNIEnv,
    _class: JClass,
    sugg_ptr: i64,
) {
    if sugg_ptr != 0 {
        bongo_suggestion_free(sugg_ptr as *mut Suggestion);
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_setLayout(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
    layout: i32,
) {
    if ptr != 0 {
        bongo_engine_set_layout(ptr as *mut BongoAndroidEngine, layout as u32);
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_app_getbongo_ime_engine_BongoNative_getLayout(
    _env: JNIEnv,
    _class: JClass,
    ptr: i64,
) -> i32 {
    if ptr != 0 {
        bongo_engine_get_layout(ptr as *mut BongoAndroidEngine) as i32
    } else {
        0
    }
}
