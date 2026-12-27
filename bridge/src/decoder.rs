//! One decoder per call; the JNI caller runs this away from Android's UI thread.
use std::{
    ffi::{c_char, c_int, c_void, CStr, CString},
    ptr::NonNull,
};

extern "C" {
    fn vosk_model_new(path: *const c_char) -> *mut c_void;
    fn vosk_model_free(model: *mut c_void);
    fn vosk_model_find_word(model: *mut c_void, word: *const c_char) -> c_int;
    fn vosk_recognizer_new(model: *mut c_void, rate: f32) -> *mut c_void;
    fn vosk_recognizer_new_grm(
        model: *mut c_void,
        rate: f32,
        grammar: *const c_char,
    ) -> *mut c_void;
    fn vosk_recognizer_free(recognizer: *mut c_void);
    fn vosk_recognizer_set_max_alternatives(recognizer: *mut c_void, count: c_int);
    fn vosk_recognizer_accept_waveform_s(
        recognizer: *mut c_void,
        data: *const i16,
        len: c_int,
    ) -> c_int;
    fn vosk_recognizer_final_result(recognizer: *mut c_void) -> *const c_char;
    fn vosk_set_log_level(level: c_int);
}
struct Model(NonNull<c_void>);
impl Drop for Model {
    fn drop(&mut self) {
        unsafe { vosk_model_free(self.0.as_ptr()) }
    }
}
struct Recognizer(NonNull<c_void>);
impl Drop for Recognizer {
    fn drop(&mut self) {
        unsafe { vosk_recognizer_free(self.0.as_ptr()) }
    }
}

pub fn decode(
    path: &str,
    samples: &[i16],
    phrases: &[String],
    usable: impl Fn(&str) -> bool,
) -> Result<String, &'static str> {
    if samples.is_empty() || samples.len() > 16000 * 15 {
        return Err("Invalid audio length");
    }
    let path = CString::new(path).map_err(|_| "Invalid model path")?;
    unsafe {
        vosk_set_log_level(-1);
        let model =
            Model(NonNull::new(vosk_model_new(path.as_ptr())).ok_or("Cannot load speech model")?);
        // Vosk silently drops unknown words; retain only complete phrases.
        let phrases = inkthrum_core::voice::supported_phrases(phrases, |word| {
            CString::new(word)
                .is_ok_and(|word| vosk_model_find_word(model.0.as_ptr(), word.as_ptr()) >= 0)
        });
        let grammar =
            CString::new(serde_json::to_string(&phrases).map_err(|_| "Invalid speech vocabulary")?)
                .map_err(|_| "Invalid speech vocabulary")?;
        let constrained = recognize(&model, samples, Some(&grammar))?;
        if usable(&constrained) {
            Ok(constrained)
        } else {
            recognize(&model, samples, None)
        }
    }
}

unsafe fn recognize(
    model: &Model,
    samples: &[i16],
    grammar: Option<&CString>,
) -> Result<String, &'static str> {
    let pointer = match grammar {
        Some(grammar) => vosk_recognizer_new_grm(model.0.as_ptr(), 16000.0, grammar.as_ptr()),
        None => vosk_recognizer_new(model.0.as_ptr(), 16000.0),
    };
    let recognizer = Recognizer(NonNull::new(pointer).ok_or("Cannot create decoder")?);
    vosk_recognizer_set_max_alternatives(recognizer.0.as_ptr(), 8);
    if vosk_recognizer_accept_waveform_s(
        recognizer.0.as_ptr(),
        samples.as_ptr(),
        samples.len() as c_int,
    ) < 0
    {
        return Err("Cannot decode audio");
    }
    let json = vosk_recognizer_final_result(recognizer.0.as_ptr());
    if json.is_null() {
        return Err("Missing speech result");
    }
    // The result is borrowed from the recognizer; copy it before RAII frees it.
    Ok(CStr::from_ptr(json).to_string_lossy().into_owned())
}
