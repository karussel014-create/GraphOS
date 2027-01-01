//! JNI entry points for `com.graphos.app.core.NativeBridge`.
//! All entry points are panic-safe and never unwind across the JNI boundary.

use crate::jni_table::{table, JByteArray, JClass, JNIEnv, JString, jboolean, jint, jlong};
use crate::{self as core, ArchiveEntryPolicy};
use std::ffi::{CStr, CString};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::ptr;

unsafe fn from_jstring(env: JNIEnv, s: JString) -> Option<String> {
    if s.is_null() { return None; }
    let t = table(env);
    let ptr = (t.GetStringUTFChars)(env, s, ptr::null_mut());
    if ptr.is_null() { return None; }
    let out = CStr::from_ptr(ptr).to_string_lossy().into_owned();
    (t.ReleaseStringUTFChars)(env, s, ptr);
    Some(out)
}

fn to_jstring(env: JNIEnv, value: &str) -> JString {
    let Ok(c) = CString::new(value.replace('\0', "")) else { return ptr::null_mut(); };
    unsafe { (table(env).NewStringUTF)(env, c.as_ptr()) }
}

fn throw_iae(env: JNIEnv, msg: &str) {
    let Ok(cname) = CString::new("java/lang/IllegalArgumentException") else { return; };
    let Ok(cmsg) = CString::new(msg.replace('\0', "")) else { return; };
    unsafe {
        let t = table(env);
        let cls = (t.FindClass)(env, cname.as_ptr());
        if !cls.is_null() {
            (t.ThrowNew)(env, cls, cmsg.as_ptr());
        }
    }
}

fn guard<F, R>(env: JNIEnv, default: R, f: F) -> R
where
    F: FnOnce() -> R + std::panic::UnwindSafe,
{
    match catch_unwind(f) {
        Ok(v) => v,
        Err(_) => {
            throw_iae(env, "GraphOS core internal error");
            default
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_nativeVersion(
    env: JNIEnv, _class: JClass,
) -> JString {
    guard(env, ptr::null_mut(), || to_jstring(env, core::VERSION))
}

#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_sanitizeRelativePath(
    env: JNIEnv, _class: JClass, path: JString,
) -> JString {
    guard(env, ptr::null_mut(), || unsafe {
        let Some(input) = from_jstring(env, path) else { return ptr::null_mut(); };
        match core::sanitize_relative_path(&input) {
            Ok(safe) => to_jstring(env, &safe),
            Err(_) => ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_validatePackageName(
    env: JNIEnv, _class: JClass, name: JString,
) -> jboolean {
    guard(env, 0, || unsafe {
        match from_jstring(env, name) {
            Some(s) => jboolean::from(core::validate_package_name(&s)),
            None => 0,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_validateSha256Hex(
    env: JNIEnv, _class: JClass, value: JString,
) -> jboolean {
    guard(env, 0, || unsafe {
        match from_jstring(env, value) {
            Some(s) => jboolean::from(core::validate_sha256_hex(&s)),
            None => 0,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_validateProotBind(
    env: JNIEnv, _class: JClass, spec: JString,
) -> jboolean {
    guard(env, 0, || unsafe {
        match from_jstring(env, spec) {
            Some(s) => jboolean::from(core::validate_proot_bind(&s)),
            None => 0,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_manifestValue(
    env: JNIEnv, _class: JClass, text: JString, key: JString,
) -> JString {
    guard(env, ptr::null_mut(), || unsafe {
        let (Some(t), Some(k)) = (from_jstring(env, text), from_jstring(env, key)) else {
            return ptr::null_mut();
        };
        match core::manifest_value(&t, &k) {
            Some(v) => to_jstring(env, &v),
            None => ptr::null_mut(),
        }
    })
}

/// Returns "" when safe, or a human-readable rejection reason.
#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_checkArchiveEntry(
    env: JNIEnv, _class: JClass,
    name: JString, link: JString,
    is_symlink: jboolean, is_hardlink: jboolean, allow_absolute_symlinks: jboolean,
) -> JString {
    guard(env, to_jstring(env, "core error"), || unsafe {
        let Some(entry) = from_jstring(env, name) else {
            return to_jstring(env, "missing entry name");
        };
        let target = from_jstring(env, link);
        let policy = ArchiveEntryPolicy {
            allow_absolute_symlinks: allow_absolute_symlinks != 0,
            ..ArchiveEntryPolicy::default()
        };
        let d = core::validate_archive_entry(
            &entry,
            target.as_deref(),
            is_symlink != 0,
            is_hardlink != 0,
            &policy,
        );
        if d.is_safe { to_jstring(env, "") } else { to_jstring(env, &d.reason) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_sha256New(
    env: JNIEnv, _class: JClass,
) -> jlong {
    guard(env, 0, || {
        Box::into_raw(Box::new(core::sha256::Sha256::new())) as jlong
    })
}

#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_sha256Update(
    env: JNIEnv, _class: JClass, handle: jlong, data: JByteArray,
) -> jboolean {
    guard(env, 0, || unsafe {
        if handle <= 0 || data.is_null() { return 0; }
        let t = table(env);
        let len = (t.GetArrayLength)(env, data);
        if len < 0 { return 0; }
        let elems = (t.GetByteArrayElements)(env, data, ptr::null_mut());
        if elems.is_null() { return 0; }
        let state = &mut *(handle as *mut core::sha256::Sha256);
        let slice = std::slice::from_raw_parts(elems as *const u8, len as usize);
        state.update(slice);
        (t.ReleaseByteArrayElements)(env, data, elems, 2 /* JNI_ABORT */);
        1
    })
}

/// Finalizes and frees the handle; returns lowercase hex digest or null.
#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_sha256Final(
    env: JNIEnv, _class: JClass, handle: jlong,
) -> JString {
    guard(env, ptr::null_mut(), || {
        if handle <= 0 { return ptr::null_mut(); }
        let state = unsafe { Box::from_raw(handle as *mut core::sha256::Sha256) };
        to_jstring(env, &core::sha256::hex(&state.finalize()))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_graphos_app_core_NativeBridge_sha256Free(
    _env: JNIEnv, _class: JClass, handle: jlong,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        if handle > 0 {
            drop(unsafe { Box::from_raw(handle as *mut core::sha256::Sha256) });
        }
    }));
}

// Keep unused parameter types referenced for documentation clarity.
#[allow(dead_code)]
fn _types(_: jint) {}
