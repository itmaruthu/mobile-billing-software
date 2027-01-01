//! The thin layer between the app and TinyASR: open a model, listen to a list as it is spoken, close.

use jni::objects::{JClass, JFloatArray, JObjectArray, JString};
use jni::sys::{jboolean, jint, jlong, jstring};
use jni::JNIEnv;
use tinyasr::{Models, Transcription, Vad, VadState};

fn open(env: &mut JNIEnv, asr: &JString, vad: &JString, threads: jint) -> Result<jlong, String> {
    let asr: String = env.get_string(asr).map_err(|e| e.to_string())?.into();
    let vad: String = env.get_string(vad).map_err(|e| e.to_string())?.into();
    let own = Vad::from_onnx(&std::fs::read(&vad).map_err(|e| e.to_string())?).map_err(str::to_string)?;
    let mut m = Models::load_file(asr, vad).map_err(str::to_string)?;
    m.set_threads(threads.max(1) as usize);
    Ok(Box::into_raw(Box::new(Ears { models: m, vad: own })) as jlong)
}

struct Ears {
    models: Models,
    vad: Vad,
}

/// Samples the voice detector takes at a time (32 ms).
const CHUNK: usize = 512;
/// Quiet chunks after which what was said is written down (0.8 s). Without this the engine waits for the end of a
/// sentence, which a shopping list does not have, for up to 20 s.
const PAUSE: usize = 25;

/// A list being spoken, for as long as it takes. It borrows the model, which the Kotlin side keeps open for longer.
struct Listening {
    ears: &'static Ears,
    expect: Vec<String>,
    heard: Transcription<'static>,
    voice: VadState,
    waiting: Vec<f32>, // less than a chunk
    speaking: bool,
    quiet: usize,
    spoke: bool, // since the last pause
}

impl Listening {
    fn fresh(ears: &'static Ears, expect: &[String]) -> Result<Transcription<'static>, String> {
        let expect: Vec<&str> = expect.iter().map(String::as_str).collect();
        let mut t = Transcription::new(&ears.models, "ta", tinyasr::DEFAULT_BEAM)?;
        t.set_context_phrases(&expect, 0.0);
        Ok(t)
    }

    fn new(ears: &'static Ears, expect: Vec<String>) -> Result<Listening, String> {
        let heard = Listening::fresh(ears, &expect)?;
        Ok(Listening { ears, expect, heard, voice: VadState::new(), waiting: Vec::new(), speaking: false, quiet: 0, spoke: false })
    }

    /// Adds sound and gives back every stretch that is complete by now.
    fn feed(&mut self, pcm: &[f32], last: bool) -> Result<Vec<String>, String> {
        let mut out = Vec::new();
        self.waiting.extend_from_slice(pcm);
        let whole = self.waiting.len() / CHUNK * CHUNK;
        let sound: Vec<f32> = self.waiting.drain(..whole).collect();
        for c in sound.chunks_exact(CHUNK) {
            self.heard.push(c);
            let p = self.ears.vad.chunk(&mut self.voice, c);
            self.speaking = p > 0.5 || (self.speaking && p > 0.35);
            self.quiet = if self.speaking { 0 } else { self.quiet + 1 };
            self.spoke |= self.speaking;
            if self.spoke && self.quiet == PAUSE {
                self.heard.finish();
                self.write(&mut out);
                self.heard = Listening::fresh(self.ears, &self.expect)?;
                self.spoke = false;
            }
        }
        if last {
            self.heard.push(&std::mem::take(&mut self.waiting));
            self.heard.finish();
        }
        self.write(&mut out);
        Ok(out)
    }

    fn write(&mut self, out: &mut Vec<String>) {
        out.extend(self.heard.by_ref().map(|piece| piece.iter().map(|w| w.text.as_str()).collect::<Vec<_>>().join(" ")));
    }
}

fn start(env: &mut JNIEnv, ears: &'static Ears, words: &JObjectArray) -> Result<jlong, String> {
    let mut expect = Vec::new();
    for i in 0..env.get_array_length(words).map_err(|e| e.to_string())? {
        let w = JString::from(env.get_object_array_element(words, i).map_err(|e| e.to_string())?);
        expect.push(String::from(env.get_string(&w).map_err(|e| e.to_string())?));
        env.delete_local_ref(w).map_err(|e| e.to_string())?;
    }
    Ok(Box::into_raw(Box::new(Listening::new(ears, expect)?)) as jlong)
}

fn feed(env: &mut JNIEnv, l: &mut Listening, pcm: &JFloatArray, last: bool) -> Result<jstring, String> {
    let n = env.get_array_length(pcm).map_err(|e| e.to_string())? as usize;
    let mut audio = vec![0f32; n];
    env.get_float_array_region(pcm, 0, &mut audio).map_err(|e| e.to_string())?;
    Ok(env.new_string(l.feed(&audio, last)?.join("\n")).map_err(|e| e.to_string())?.into_raw())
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
pub extern "system" fn Java_com_vaaikanakku_speech_TinyAsr_start(mut env: JNIEnv, _c: JClass, model: jlong, words: JObjectArray) -> jlong {
    // SAFETY: TinyAsr passes only what `open` returned, holds a lock, and stops every session before `close`.
    let ears: &'static Ears = unsafe { &*(model as *const Ears) };
    let r = start(&mut env, ears, &words);
    or_throw(&mut env, r, 0)
}

#[no_mangle]
pub extern "system" fn Java_com_vaaikanakku_speech_TinyAsr_feed(mut env: JNIEnv, _c: JClass, session: jlong, pcm: JFloatArray, last: jboolean) -> jstring {
    // SAFETY: the session came from `start`, is not stopped yet, and the lock keeps other threads out.
    let l = unsafe { &mut *(session as *mut Listening) };
    let r = feed(&mut env, l, &pcm, last != 0);
    or_throw(&mut env, r, std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_vaaikanakku_speech_TinyAsr_stop(_env: JNIEnv, _c: JClass, session: jlong) {
    // SAFETY: called once per `start`, before the model is closed.
    drop(unsafe { Box::from_raw(session as *mut Listening) });
}

#[no_mangle]
pub extern "system" fn Java_com_vaaikanakku_speech_TinyAsr_close(_env: JNIEnv, _c: JClass, model: jlong) {
    // SAFETY: TinyAsr calls this once per `open` and forgets the pointer.
    drop(unsafe { Box::from_raw(model as *mut Ears) });
}
