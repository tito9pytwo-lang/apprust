use std::ffi::{c_char, c_void, CStr};
use std::mem::transmute;
use std::ptr;
use std::sync::{Arc, Mutex};

use crate::events::{EngineEvent, EventPriority, EventType};
use crate::protocol::{decode_config, CONFIG_ARRAY_LEN, DIAGNOSTICS_ARRAY_LEN, SNAPSHOT_ARRAY_LEN};
use crate::CapsuleEngine;

pub type JInt = i32;
pub type JSize = i32;
pub type JLong = i64;
pub type JBoolean = u8;
pub type JClass = *mut c_void;
pub type JString = *mut c_void;
pub type JArray = *mut c_void;
pub type JLongArray = *mut c_void;
pub type JNIEnvPtr = *mut *const *const c_void;

// Verified slot indices against Android NDK 28 sysroot/usr/include/jni.h JNINativeInterface:
const SLOT_GET_STRING_UTF_CHARS: usize = 169;
const SLOT_RELEASE_STRING_UTF_CHARS: usize = 170;
const SLOT_GET_ARRAY_LENGTH: usize = 171;
const SLOT_NEW_LONG_ARRAY: usize = 180;
const SLOT_GET_LONG_ARRAY_REGION: usize = 204;
const SLOT_SET_LONG_ARRAY_REGION: usize = 212;

type FnGetStringUTFChars =
    unsafe extern "system" fn(JNIEnvPtr, JString, *mut JBoolean) -> *const c_char;
type FnReleaseStringUTFChars =
    unsafe extern "system" fn(JNIEnvPtr, JString, *const c_char);
type FnGetArrayLength = unsafe extern "system" fn(JNIEnvPtr, JArray) -> JSize;
type FnNewLongArray = unsafe extern "system" fn(JNIEnvPtr, JSize) -> JLongArray;
type FnGetLongArrayRegion =
    unsafe extern "system" fn(JNIEnvPtr, JLongArray, JSize, JSize, *mut JLong);
type FnSetLongArrayRegion =
    unsafe extern "system" fn(JNIEnvPtr, JLongArray, JSize, JSize, *const JLong);

struct EngineHandle {
    engine: Mutex<CapsuleEngine>,
}

#[inline]
unsafe fn jni_fn_ptr(env: JNIEnvPtr, slot: usize) -> *const c_void {
    let table = unsafe { *env };
    unsafe { *table.add(slot) }
}

unsafe fn jstring_to_string(env: JNIEnvPtr, s: JString) -> String {
    if env.is_null() || s.is_null() {
        return String::new();
    }
    let get_utf_ptr = unsafe { jni_fn_ptr(env, SLOT_GET_STRING_UTF_CHARS) };
    let rel_utf_ptr = unsafe { jni_fn_ptr(env, SLOT_RELEASE_STRING_UTF_CHARS) };
    if get_utf_ptr.is_null() || rel_utf_ptr.is_null() {
        return String::new();
    }
    let get_utf: FnGetStringUTFChars = unsafe { transmute(get_utf_ptr) };
    let rel_utf: FnReleaseStringUTFChars = unsafe { transmute(rel_utf_ptr) };

    let mut is_copy: JBoolean = 0;
    let ptr_chars = unsafe { get_utf(env, s, &mut is_copy) };
    if ptr_chars.is_null() {
        return String::new();
    }
    let result = unsafe { CStr::from_ptr(ptr_chars) }
        .to_string_lossy()
        .into_owned();
    unsafe { rel_utf(env, s, ptr_chars) };
    result
}

unsafe fn to_jlong_array(env: JNIEnvPtr, data: &[i64]) -> JLongArray {
    if env.is_null() {
        return ptr::null_mut();
    }
    let new_ptr = unsafe { jni_fn_ptr(env, SLOT_NEW_LONG_ARRAY) };
    let set_ptr = unsafe { jni_fn_ptr(env, SLOT_SET_LONG_ARRAY_REGION) };
    if new_ptr.is_null() || set_ptr.is_null() {
        return ptr::null_mut();
    }
    let new_arr: FnNewLongArray = unsafe { transmute(new_ptr) };
    let set_region: FnSetLongArrayRegion = unsafe { transmute(set_ptr) };

    let len = data.len() as JSize;
    let jarr = unsafe { new_arr(env, len) };
    if jarr.is_null() {
        return ptr::null_mut();
    }
    unsafe { set_region(env, jarr, 0, len, data.as_ptr()) };
    jarr
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_example_engine_NativeCapsuleEngine_nativeCreateEngine(
    _env: JNIEnvPtr,
    _class: JClass,
) -> JLong {
    let boxed = Arc::new(EngineHandle {
        engine: Mutex::new(CapsuleEngine::new()),
    });
    Arc::into_raw(boxed) as JLong
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_example_engine_NativeCapsuleEngine_nativeDestroyEngine(
    _env: JNIEnvPtr,
    _class: JClass,
    handle: JLong,
) {
    if handle == 0 {
        return;
    }
    let ptr_handle = handle as *const EngineHandle;
    unsafe {
        drop(Arc::from_raw(ptr_handle));
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_example_engine_NativeCapsuleEngine_nativeUpdateConfig(
    env: JNIEnvPtr,
    _class: JClass,
    handle: JLong,
    config_arr: JLongArray,
    now_ms: JLong,
) -> JLongArray {
    if handle == 0 || env.is_null() || config_arr.is_null() {
        return ptr::null_mut();
    }
    let len_ptr = unsafe { jni_fn_ptr(env, SLOT_GET_ARRAY_LENGTH) };
    let get_ptr = unsafe { jni_fn_ptr(env, SLOT_GET_LONG_ARRAY_REGION) };
    if len_ptr.is_null() || get_ptr.is_null() {
        return ptr::null_mut();
    }
    let get_len: FnGetArrayLength = unsafe { transmute(len_ptr) };
    let get_region: FnGetLongArrayRegion = unsafe { transmute(get_ptr) };

    let len = unsafe { get_len(env, config_arr) } as usize;
    if len < CONFIG_ARRAY_LEN {
        return ptr::null_mut();
    }
    let mut buf = [0i64; CONFIG_ARRAY_LEN];
    unsafe { get_region(env, config_arr, 0, CONFIG_ARRAY_LEN as JSize, buf.as_mut_ptr()) };
    let cfg = decode_config(&buf);

    let arc = unsafe {
        let p = handle as *const EngineHandle;
        Arc::increment_strong_count(p);
        Arc::from_raw(p)
    };

    let snap = match arc.engine.lock() {
        Ok(mut guard) => guard.update_config(cfg, now_ms.max(0) as u64),
        Err(poisoned) => poisoned
            .into_inner()
            .update_config(cfg, now_ms.max(0) as u64),
    };

    match snap {
        Some(arr) => unsafe { to_jlong_array(env, &arr) },
        None => ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_example_engine_NativeCapsuleEngine_nativeDispatchEvent(
    env: JNIEnvPtr,
    _class: JClass,
    handle: JLong,
    event_type_code: JInt,
    priority_code: JInt,
    timestamp_ms: JLong,
    source_seq: JLong,
    arg0: JLong,
    arg1: JLong,
    arg2: JLong,
    flag_bits: JInt,
    str_a: JString,
    str_b: JString,
    str_c: JString,
    str_d: JString,
) -> JLongArray {
    if handle == 0 || env.is_null() {
        return ptr::null_mut();
    }
    let Some(event_type) = EventType::from_i32(event_type_code) else {
        return ptr::null_mut();
    };
    let priority = EventPriority::from_i32(priority_code, event_type.default_priority());

    let sa = unsafe { jstring_to_string(env, str_a) };
    let sb = unsafe { jstring_to_string(env, str_b) };
    let sc = unsafe { jstring_to_string(env, str_c) };
    let sd = unsafe { jstring_to_string(env, str_d) };

    let event = EngineEvent {
        event_type,
        priority,
        timestamp_ms: timestamp_ms.max(0) as u64,
        source_seq: source_seq.max(0) as u64,
        generation: 0,
        arg0,
        arg1,
        arg2,
        flag_bits,
        str_a: sa,
        str_b: sb,
        str_c: sc,
        str_d: sd,
    };

    let arc = unsafe {
        let p = handle as *const EngineHandle;
        Arc::increment_strong_count(p);
        Arc::from_raw(p)
    };

    let snap = match arc.engine.lock() {
        Ok(mut guard) => guard.dispatch_event(event),
        Err(poisoned) => poisoned.into_inner().dispatch_event(event),
    };

    match snap {
        Some(arr) => unsafe { to_jlong_array(env, &arr) },
        None => ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_example_engine_NativeCapsuleEngine_nativeTick(
    env: JNIEnvPtr,
    _class: JClass,
    handle: JLong,
    now_ms: JLong,
) -> JLongArray {
    if handle == 0 || env.is_null() {
        return ptr::null_mut();
    }
    let arc = unsafe {
        let p = handle as *const EngineHandle;
        Arc::increment_strong_count(p);
        Arc::from_raw(p)
    };

    let snap = match arc.engine.lock() {
        Ok(mut guard) => guard.tick(now_ms.max(0) as u64),
        Err(poisoned) => poisoned.into_inner().tick(now_ms.max(0) as u64),
    };

    match snap {
        Some(arr) => unsafe { to_jlong_array(env, &arr) },
        None => ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_example_engine_NativeCapsuleEngine_nativePollSnapshot(
    env: JNIEnvPtr,
    _class: JClass,
    handle: JLong,
    last_seen_version: JLong,
    now_ms: JLong,
) -> JLongArray {
    if handle == 0 || env.is_null() {
        return ptr::null_mut();
    }
    let arc = unsafe {
        let p = handle as *const EngineHandle;
        Arc::increment_strong_count(p);
        Arc::from_raw(p)
    };

    let snap: Option<[i64; SNAPSHOT_ARRAY_LEN]> = match arc.engine.lock() {
        Ok(guard) => guard.snapshot_if_newer(last_seen_version, now_ms.max(0) as u64),
        Err(poisoned) => poisoned
            .into_inner()
            .snapshot_if_newer(last_seen_version, now_ms.max(0) as u64),
    };

    match snap {
        Some(arr) => unsafe { to_jlong_array(env, &arr) },
        None => ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_example_engine_NativeCapsuleEngine_nativeGetDiagnostics(
    env: JNIEnvPtr,
    _class: JClass,
    handle: JLong,
) -> JLongArray {
    if handle == 0 || env.is_null() {
        return ptr::null_mut();
    }
    let arc = unsafe {
        let p = handle as *const EngineHandle;
        Arc::increment_strong_count(p);
        Arc::from_raw(p)
    };

    let diag: [i64; DIAGNOSTICS_ARRAY_LEN] = match arc.engine.lock() {
        Ok(guard) => guard.diagnostics(),
        Err(poisoned) => poisoned.into_inner().diagnostics(),
    };

    unsafe { to_jlong_array(env, &diag) }
}
