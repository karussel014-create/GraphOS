//! GraphOS Core
//!
//! Dependency-free core logic for GraphOS 0.11:
//! - safe relative-path sanitization and root containment for archive extraction
//! - archive entry/symlink/hardlink validation (rootfs-aware)
//! - manifest parsing and lookup
//! - package name, SHA-256 hex, and PRoot bind-spec validation
//! - streaming SHA-256 for large rootfs archives
//!
//! Exposed both as a plain C ABI and as JNI symbols consumed by
//! `com.graphos.app.core.NativeBridge` in the Android app. The app has a
//! Kotlin fallback when the native library is unavailable.

mod jni;
mod jni_table;
pub mod sha256;

use std::collections::BTreeMap;
use std::ffi::{CStr, CString};
use std::os::raw::{c_char, c_void};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::{Component, Path, PathBuf};

pub const VERSION: &str = "0.11.0";

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct CoreError {
    pub code: &'static str,
    pub message: String,
}

impl CoreError {
    pub fn new(code: &'static str, message: impl Into<String>) -> Self {
        Self { code, message: message.into() }
    }
}

pub type CoreResult<T> = Result<T, CoreError>;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ArchiveEntryPolicy {
    pub max_path_bytes: usize,
    pub max_link_bytes: usize,
    /// Ubuntu rootfs tarballs contain in-root absolute symlinks such as `/bin -> usr/bin`.
    /// SAF/user archives should keep this false.
    pub allow_absolute_symlinks: bool,
}

impl Default for ArchiveEntryPolicy {
    fn default() -> Self {
        Self {
            max_path_bytes: 4096,
            max_link_bytes: 4096,
            allow_absolute_symlinks: false,
        }
    }
}

impl ArchiveEntryPolicy {
    pub fn for_rootfs() -> Self {
        Self { allow_absolute_symlinks: true, ..Self::default() }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ArchiveEntryDecision {
    pub safe_relative_path: String,
    pub is_safe: bool,
    pub reason: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Default)]
pub struct RuntimeManifest {
    pub ubuntu_version: String,
    pub rootfs_archive: String,
    pub rootfs_url: String,
    pub rootfs_sha256: String,
}

/// Normalize a user/archive path into a safe relative path.
/// Rejects absolute paths, parent traversal, NULs, and overlong paths.
pub fn sanitize_relative_path(input: &str) -> CoreResult<String> {
    if input.is_empty() {
        return Err(CoreError::new("empty_path", "path is empty"));
    }
    if input.as_bytes().contains(&0) {
        return Err(CoreError::new("nul_byte", "path contains NUL byte"));
    }
    if input.len() > 4096 {
        return Err(CoreError::new("path_too_long", "path is too long"));
    }

    let normalized = input.replace('\\', "/");
    if normalized.starts_with('/') {
        return Err(CoreError::new("absolute_path", "absolute paths are not allowed"));
    }
    let mut parts: Vec<String> = Vec::new();
    for comp in Path::new(&normalized).components() {
        match comp {
            Component::CurDir => {}
            Component::Normal(s) => {
                let part = s.to_string_lossy().into_owned();
                if part.is_empty() || part == "." || part == ".." {
                    return Err(CoreError::new("invalid_component", "invalid path component"));
                }
                parts.push(part);
            }
            Component::ParentDir => {
                return Err(CoreError::new("path_traversal", "path traversal is not allowed"));
            }
            Component::Prefix(_) | Component::RootDir => {
                return Err(CoreError::new("absolute_path", "absolute paths are not allowed"));
            }
        }
    }
    if parts.is_empty() {
        return Err(CoreError::new("empty_path", "path resolves to empty"));
    }
    Ok(parts.join("/"))
}

/// Resolve a sanitized relative path under `root`, verifying lexical containment.
pub fn resolve_under_root(root: &str, relative: &str) -> CoreResult<String> {
    let safe = sanitize_relative_path(relative)?;
    let root_norm = normalize_lexical(Path::new(root));
    let mut full = PathBuf::from(root);
    for part in safe.split('/') {
        full.push(part);
    }
    let full_norm = normalize_lexical(&full);
    let root_prefix = root_norm.trim_end_matches('/');
    let ok = full_norm == root_prefix
        || full_norm.starts_with(root_prefix)
            && full_norm[root_prefix.len()..].starts_with('/');
    if !ok {
        return Err(CoreError::new("escape_root", "resolved path escapes root"));
    }
    Ok(full.to_string_lossy().into_owned())
}

fn normalize_lexical(path: &Path) -> String {
    let mut prefix: Option<String> = None;
    let mut has_root = false;
    let mut parts: Vec<String> = Vec::new();
    for c in path.components() {
        match c {
            Component::Prefix(p) => prefix = Some(p.as_os_str().to_string_lossy().into_owned()),
            Component::RootDir => has_root = true,
            Component::CurDir => {}
            Component::ParentDir => { parts.pop(); }
            Component::Normal(s) => parts.push(s.to_string_lossy().into_owned()),
        }
    }
    let mut out = String::new();
    if let Some(p) = prefix { out.push_str(&p); }
    if has_root { out.push('/'); }
    out.push_str(&parts.join("/"));
    if out.is_empty() { "/".to_string() } else { out }
}

/// Resolve a symlink/hardlink target lexically relative to the rootfs root.
/// Absolute link targets are interpreted inside the rootfs (as PRoot does),
/// never against the host filesystem.
fn link_target_stays_within_root(entry_safe: &str, target: &str) -> bool {
    if target.as_bytes().contains(&0) || target.len() > 4096 {
        return false;
    }
    let target_norm = target.replace('\\', "/");
    let mut resolved: Vec<String> = Vec::new();
    if target_norm.starts_with('/') {
        // absolute inside the rootfs: resolve from virtual "/"
    } else {
        if let Some(parent) = Path::new(entry_safe).parent() {
            for c in parent.components() {
                if let Component::Normal(s) = c {
                    resolved.push(s.to_string_lossy().into_owned());
                }
            }
        }
    }
    for c in Path::new(&target_norm).components() {
        match c {
            Component::Normal(s) => resolved.push(s.to_string_lossy().into_owned()),
            Component::ParentDir => { if resolved.pop().is_none() { return false; } }
            Component::CurDir => {}
            Component::RootDir | Component::Prefix(_) => return false,
        }
    }
    !resolved.is_empty()
}

/// Validate one archive entry (path + optional link target) before extraction.
pub fn validate_archive_entry(
    entry_name: &str,
    link_target: Option<&str>,
    is_symlink: bool,
    is_hardlink: bool,
    policy: &ArchiveEntryPolicy,
) -> ArchiveEntryDecision {
    let safe = match sanitize_relative_path(entry_name) {
        Ok(s) => s,
        Err(e) => return ArchiveEntryDecision { safe_relative_path: String::new(), is_safe: false, reason: e.message },
    };
    if safe.as_bytes().len() > policy.max_path_bytes {
        return ArchiveEntryDecision { safe_relative_path: safe, is_safe: false, reason: "path too long".into() };
    }

    if is_symlink {
        let target = match link_target {
            Some(t) if !t.is_empty() => t,
            _ => return ArchiveEntryDecision { safe_relative_path: safe, is_safe: false, reason: "symlink target missing".into() },
        };
        if target.as_bytes().len() > policy.max_link_bytes {
            return ArchiveEntryDecision { safe_relative_path: safe, is_safe: false, reason: "symlink target too long".into() };
        }
        if target.starts_with('/') && !policy.allow_absolute_symlinks {
            return ArchiveEntryDecision { safe_relative_path: safe, is_safe: false, reason: "absolute symlink not allowed".into() };
        }
        if !link_target_stays_within_root(&safe, target) {
            return ArchiveEntryDecision { safe_relative_path: safe, is_safe: false, reason: "symlink escapes root".into() };
        }
    }

    if is_hardlink {
        let target = match link_target {
            Some(t) if !t.is_empty() => t,
            _ => return ArchiveEntryDecision { safe_relative_path: safe, is_safe: false, reason: "hardlink target missing".into() },
        };
        if target.starts_with('/') {
            return ArchiveEntryDecision { safe_relative_path: safe, is_safe: false, reason: "absolute hardlink not allowed".into() };
        }
        if let Err(e) = sanitize_relative_path(target) {
            return ArchiveEntryDecision {
                safe_relative_path: safe,
                is_safe: false,
                reason: format!("unsafe hardlink target: {}", e.message),
            };
        }
    }

    ArchiveEntryDecision { safe_relative_path: safe, is_safe: true, reason: "ok".into() }
}

/// Parse a simple KEY=VALUE manifest (lines starting with # are ignored).
pub fn parse_manifest(text: &str) -> BTreeMap<String, String> {
    let mut out = BTreeMap::new();
    for line in text.lines() {
        let t = line.trim();
        if t.is_empty() || t.starts_with('#') { continue; }
        if let Some((k, v)) = t.split_once('=') {
            let key = k.trim();
            if !key.is_empty() {
                out.insert(key.to_string(), v.trim().to_string());
            }
        }
    }
    out
}

pub fn manifest_value(text: &str, key: &str) -> Option<String> {
    parse_manifest(text).get(key).cloned()
}

pub fn manifest_from_text(text: &str) -> RuntimeManifest {
    let map = parse_manifest(text);
    RuntimeManifest {
        ubuntu_version: map.get("ubuntu.version").cloned().unwrap_or_default(),
        rootfs_archive: map.get("rootfs.archive").cloned().unwrap_or_default(),
        rootfs_url: map.get("rootfs.url").cloned().unwrap_or_default(),
        rootfs_sha256: map.get("rootfs.sha256").cloned().unwrap_or_default(),
    }
}

pub fn validate_sha256_hex(s: &str) -> bool {
    let t = s.trim();
    t.len() == 64 && t.bytes().all(|b| b.is_ascii_hexdigit())
}

/// Debian/Ubuntu package names: lowercase-ish alphanumerics plus `. + -`.
pub fn validate_package_name(name: &str) -> bool {
    let t = name.trim();
    !t.is_empty()
        && t.len() <= 128
        && t.bytes().all(|b| b.is_ascii_alphanumeric() || matches!(b, b'.' | b'+' | b'-'))
}

pub fn sanitize_package_name(name: &str) -> CoreResult<String> {
    let t = name.trim();
    if validate_package_name(t) {
        Ok(t.to_string())
    } else {
        Err(CoreError::new("invalid_package_name", "package name contains unsupported characters"))
    }
}

/// Validate a PRoot bind specification: `/host` or `/host:/guest`.
pub fn validate_proot_bind(spec: &str) -> bool {
    if spec.is_empty() || spec.len() > 4096 || spec.as_bytes().contains(&0) {
        return false;
    }
    let parts: Vec<&str> = spec.split(':').collect();
    if parts.is_empty() || parts.len() > 2 {
        return false;
    }
    parts.iter().all(|p| p.starts_with('/') && !p.contains("..") && !p.contains('\0'))
}

pub fn suggest_runtime_layout(files_dir: &str) -> BTreeMap<String, String> {
    let root = files_dir.trim_end_matches('/');
    let mut m = BTreeMap::new();
    m.insert("runtime_dir".into(), format!("{root}/runtime"));
    m.insert("rootfs_dir".into(), format!("{root}/runtime/rootfs"));
    m.insert("bin_dir".into(), format!("{root}/runtime/bin"));
    m.insert("tmp_dir".into(), format!("{root}/runtime/tmp"));
    m.insert("manifest".into(), format!("{root}/runtime/manifest.properties"));
    m.insert("state".into(), format!("{root}/runtime/state.properties"));
    m
}

pub fn version() -> &'static str { VERSION }

// ---------------------------------------------------------------------------
// C ABI (panic-safe, caller frees returned strings with graphos_string_free)
// ---------------------------------------------------------------------------

fn c_string(s: impl Into<String>) -> *mut c_char {
    CString::new(s.into().replace('\0', ""))
        .map(|c| c.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "C" fn graphos_version() -> *mut c_char {
    c_string(VERSION)
}

#[no_mangle]
pub extern "C" fn graphos_string_free(ptr: *mut c_char) {
    if !ptr.is_null() {
        unsafe { drop(CString::from_raw(ptr)); }
    }
}

#[no_mangle]
pub extern "C" fn graphos_validate_package_name(name: *const c_char) -> i32 {
    catch_unwind(AssertUnwindSafe(|| {
        if name.is_null() { return 0; }
        match unsafe { CStr::from_ptr(name) }.to_str() {
            Ok(s) => i32::from(validate_package_name(s)),
            Err(_) => 0,
        }
    })).unwrap_or(0)
}

#[no_mangle]
pub extern "C" fn graphos_sanitize_relative_path(path: *const c_char) -> *mut c_char {
    catch_unwind(AssertUnwindSafe(|| {
        if path.is_null() { return std::ptr::null_mut(); }
        let Ok(s) = unsafe { CStr::from_ptr(path) }.to_str() else { return std::ptr::null_mut(); };
        match sanitize_relative_path(s) {
            Ok(v) => c_string(v),
            Err(_) => std::ptr::null_mut(),
        }
    })).unwrap_or(std::ptr::null_mut())
}

/// Streaming SHA-256 C state handle.
#[no_mangle]
pub extern "C" fn graphos_sha256_new() -> *mut c_void {
    catch_unwind(AssertUnwindSafe(|| {
        Box::into_raw(Box::new(sha256::Sha256::new())) as *mut c_void
    })).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "C" fn graphos_sha256_update(state: *mut c_void, data: *const u8, len: usize) -> i32 {
    catch_unwind(AssertUnwindSafe(|| {
        if state.is_null() || (data.is_null() && len > 0) { return 0; }
        let s = unsafe { &mut *(state as *mut sha256::Sha256) };
        let slice = if len == 0 { &[] } else { unsafe { std::slice::from_raw_parts(data, len) } };
        s.update(slice);
        1
    })).unwrap_or(0)
}

/// Writes 64 lowercase hex chars (+ NUL) into `out_hex`, returns 1 on success.
#[no_mangle]
pub extern "C" fn graphos_sha256_final(state: *mut c_void, out_hex: *mut c_char) -> i32 {
    catch_unwind(AssertUnwindSafe(|| {
        if state.is_null() || out_hex.is_null() { return 0; }
        let s = unsafe { Box::from_raw(state as *mut sha256::Sha256) };
        let text = sha256::hex(&s.finalize());
        let bytes = text.as_bytes();
        if bytes.len() != 64 { return 0; }
        unsafe {
            std::ptr::copy_nonoverlapping(bytes.as_ptr(), out_hex as *mut u8, 64);
            *out_hex.add(64) = 0;
        }
        1
    })).unwrap_or(0)
}

#[no_mangle]
pub extern "C" fn graphos_sha256_free(state: *mut c_void) {
    if !state.is_null() {
        let _ = catch_unwind(AssertUnwindSafe(|| {
            drop(unsafe { Box::from_raw(state as *mut sha256::Sha256) });
        }));
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn version_works() {
        assert_eq!(version(), "0.11.0");
    }

    #[test]
    fn sanitize_blocks_traversal() {
        assert!(sanitize_relative_path("../etc/passwd").is_err());
        assert!(sanitize_relative_path("/etc/passwd").is_err());
        assert!(sanitize_relative_path("a/../../b").is_err());
        assert_eq!(sanitize_relative_path("a/./b/c").unwrap(), "a/b/c");
        assert_eq!(sanitize_relative_path("a\\b\\c").unwrap(), "a/b/c");
    }

    #[test]
    fn resolve_under_root_checks_boundary() {
        assert_eq!(resolve_under_root("/app/runtime/rootfs", "usr/bin/bash").unwrap(),
            "/app/runtime/rootfs/usr/bin/bash");
        assert!(resolve_under_root("/app/root", "../root2/evil").is_err());
        assert!(resolve_under_root("/app/root", "../../etc/passwd").is_err());
    }

    #[test]
    fn validates_archive_symlinks() {
        let strict = ArchiveEntryPolicy::default();
        let d = validate_archive_entry("usr/bin/sh", Some("../../../../etc/passwd"), true, false, &strict);
        assert!(!d.is_safe);
        let d = validate_archive_entry("usr/bin/sh", Some("/bin/dash"), true, false, &strict);
        assert!(!d.is_safe);
        // Rootfs policy permits in-root absolute symlinks used by Ubuntu base images.
        let rootfs = ArchiveEntryPolicy::for_rootfs();
        let ok = validate_archive_entry("bin", Some("usr/bin"), true, false, &rootfs);
        assert!(ok.is_safe);
        let d = validate_archive_entry("bin/evil", Some("../../../../etc/passwd"), true, false, &rootfs);
        assert!(!d.is_safe);
    }

    #[test]
    fn validates_hardlink() {
        let p = ArchiveEntryPolicy::default();
        let d = validate_archive_entry("usr/bin/a", Some("../etc/passwd"), false, true, &p);
        assert!(!d.is_safe);
        let ok = validate_archive_entry("usr/bin/a", Some("usr/bin/b"), false, true, &p);
        assert!(ok.is_safe);
    }

    #[test]
    fn parses_manifest() {
        let m = manifest_from_text("ubuntu.version=Ubuntu 24.04.3\nrootfs.archive=x.tar.gz\n#c\nrootfs.sha256=abc\n");
        assert_eq!(m.ubuntu_version, "Ubuntu 24.04.3");
        assert_eq!(m.rootfs_archive, "x.tar.gz");
        assert_eq!(m.rootfs_sha256, "abc");
        assert_eq!(manifest_value("a=1\nb=2\n", "b").as_deref(), Some("2"));
    }

    #[test]
    fn package_name_validation() {
        assert!(validate_package_name("python3"));
        assert!(validate_package_name("g++"));
        assert!(!validate_package_name("python3;rm -rf /"));
        assert!(!validate_package_name("../bad"));
    }

    #[test]
    fn sha256_validation() {
        assert!(validate_sha256_hex("7b2dced6dd56ad5e4a813fa25c8de307b655fdabc6ea9213175a92c48dabb048"));
        assert!(!validate_sha256_hex("xyz"));
    }

    #[test]
    fn proot_bind_validation() {
        assert!(validate_proot_bind("/dev"));
        assert!(validate_proot_bind("/data/data/com.graphos.app/files:/mnt/graphos"));
        assert!(!validate_proot_bind("/data/../../etc:/mnt/x"));
        assert!(!validate_proot_bind("relative/path"));
    }

    #[test]
    fn c_abi_smoke() {
        unsafe {
            let v = graphos_version();
            assert_eq!(CStr::from_ptr(v).to_str().unwrap(), "0.11.0");
            graphos_string_free(v);
            let p = CString::new("a/../b").unwrap();
            assert!(graphos_sanitize_relative_path(p.as_ptr()).is_null());
            let p2 = CString::new("g++").unwrap();
            assert_eq!(graphos_validate_package_name(p2.as_ptr()), 1);
        }
    }
}
