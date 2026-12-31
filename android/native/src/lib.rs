//! The thin layer between the app and TinyASR: open a model, turn one recording into text, close.

use jni::objects::{JClass, JFloatArray, JObjectArray, JString};
use jni::sys::{jint, jlong, jstring};
use jni::JNIEnv;
use tinyasr::{Models, Transcription};

fn open(env: &mut JNIEnv, asr: &JString, vad: &JString, threads: jint) -> Result<jlong, String> {
    let asr: String = env.get_string(asr).map_err(|e| e.to_string())?.into();
    let vad: String = env.get_string(vad).map_err(|e| e.to_string())?.into();
    let mut m = Models::load_file(asr, vad).map_err(str::to_string)?;
    m.set_threads(threads.max(1) as usize);
    Ok(Box::into_raw(Box::new(m)) as jlong)
}

fn hear(env: &mut JNIEnv, m: &Models, pcm: &JFloatArray, words: &JObjectArray) -> Result<jstring, String> {
    let n = env.get_array_length(pcm).map_err(|e| e.to_string())? as usize;
    let mut audio = vec![0f32; n];
    env.get_float_array_region(pcm, 0, &mut audio).map_err(|e| e.to_string())?;
    let mut expect = Vec::new();
    for i in 0..env.get_array_length(words).map_err(|e| e.to_string())? {
        let w = JString::from(env.get_object_array_element(words, i).map_err(|e| e.to_string())?);
        expect.push(String::from(env.get_string(&w).map_err(|e| e.to_string())?));
        env.delete_local_ref(w).map_err(|e| e.to_string())?;
    }
    let expect: Vec<&str> = expect.iter().map(String::as_str).collect();

    let mut t = Transcription::new(m, "ta", tinyasr::DEFAULT_BEAM)?;
    t.set_context_phrases(&expect, 0.0);
    t.push(&audio);
    t.finish();
    let text: Vec<String> = t.flatten().map(|w| w.text.to_string()).collect();
    Ok(env.new_string(text.join(" ")).map_err(|e| e.to_string())?.into_raw())
}

fn or_throw<T>(env: &mut JNIEnv, r: Result<T, String>, none: T) -> T {
    r.unwrap_or_else(|e| {
        let _ = env.throw_new("java/lang/IllegalStateException", e);
        none
    })
}

#[no_mangle]
pub extern "system" fn Java_com_vaaikanakku_speech_TinyAsr_open(mut env: JNIEnv, _c: JClass, asr: JString, vad: JString, threads: jint) -> jlong {
    let r = open(&mut env, &asr, &vad, threads);
    or_throw(&mut env, r, 0)
}

#[no_mangle]
pub extern "system" fn Java_com_vaaikanakku_speech_TinyAsr_hear(mut env: JNIEnv, _c: JClass, model: jlong, pcm: JFloatArray, words: JObjectArray) -> jstring {
    // SAFETY: TinyAsr passes only what `open` returned, and holds a lock so that `close` cannot run meanwhile.
    let m = unsafe { &*(model as *const Models) };
    let r = hear(&mut env, m, &pcm, &words);
    or_throw(&mut env, r, std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_vaaikanakku_speech_TinyAsr_close(_env: JNIEnv, _c: JClass, model: jlong) {
    // SAFETY: TinyAsr calls this once per `open` and forgets the pointer.
    drop(unsafe { Box::from_raw(model as *mut Models) });
}
