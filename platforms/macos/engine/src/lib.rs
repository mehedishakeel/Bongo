// AvroBangla Engine - wraps shared bongo-core and riti for macOS IME use.
// riti's #[no_mangle] extern "C" symbols are linked directly into the staticlib.

extern crate bongo_core;
extern crate riti;

pub use riti::keycodes;

/// Convert a macOS character (from NSEvent.characters) to a riti keycode.
#[no_mangle]
pub extern "C" fn avro_keycode_for_char(ch: u32) -> u16 {
    bongo_core::keycode_for_char(ch)
}
