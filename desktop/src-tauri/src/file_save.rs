use serde::{Deserialize, Serialize};
use std::fs::{self, File, OpenOptions};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};

static TEMP_COUNTER: AtomicU64 = AtomicU64::new(1);

const PREFERENCES_FILENAME: &str = "preferences.json";
const MAX_DISAMBIGUATION_ATTEMPTS: usize = 1000;

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SaveFileFilter {
    pub name: String,
    pub extensions: Vec<String>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SaveDialogRequest {
    pub title: Option<String>,
    pub default_file_name: String,
    pub default_extension: Option<String>,
    #[serde(default)]
    pub filters: Vec<SaveFileFilter>,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SavedFileInfo {
    pub path: String,
    pub file_name: String,
    pub bytes_written: usize,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct DesktopPreferences {
    last_save_dir: Option<String>,
}

/// Strips OS-unsafe filename characters, path separators, and control characters.
pub fn sanitize_file_name(raw: &str, fallback: &str) -> String {
    let mut cleaned = String::with_capacity(raw.len());
    for ch in raw.trim().chars() {
        let invalid = matches!(
            ch,
            '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|' | '\0'
        ) || ch.is_control();
        cleaned.push(if invalid { '-' } else { ch });
    }
    let trimmed = cleaned.trim().trim_end_matches(['.', ' ']).trim();
    if trimmed.is_empty() || trimmed == "." || trimmed == ".." {
        fallback.to_string()
    } else {
        trimmed.to_string()
    }
}

/// Ensures the suggested filename has a valid extension when `default_extension` is provided.
pub fn ensure_default_extension(file_name: &str, default_extension: Option<&str>) -> String {
    let ext = match default_extension {
        Some(e) => e.trim().trim_start_matches('.').to_ascii_lowercase(),
        None => String::new(),
    };
    let path = Path::new(file_name);
    if ext.is_empty() || path.extension().is_some() {
        file_name.to_string()
    } else {
        format!("{file_name}.{ext}")
    }
}

/// Resolves the final save target path.
/// If the user omitted an extension and an implicit extension is appended, checks for collisions
/// and disambiguates (`name (1).ext`) so an existing file is not overwritten without a prompt.
pub fn resolve_save_target_path(chosen: &Path, default_extension: Option<&str>) -> PathBuf {
    if chosen.extension().is_some() {
        return chosen.to_path_buf();
    }
    let ext = match default_extension {
        Some(e) if !e.trim().trim_start_matches('.').is_empty() => {
            e.trim().trim_start_matches('.').to_ascii_lowercase()
        }
        _ => return chosen.to_path_buf(),
    };

    let candidate = chosen.with_extension(&ext);
    if !candidate.exists() {
        return candidate;
    }

    let parent = chosen.parent().unwrap_or_else(|| Path::new("."));
    let stem = chosen
        .file_stem()
        .and_then(|s| s.to_str())
        .filter(|s| !s.is_empty())
        .unwrap_or("download");

    for index in 1..=MAX_DISAMBIGUATION_ATTEMPTS {
        let numbered = parent.join(format!("{stem} ({index}).{ext}"));
        if !numbered.exists() {
            return numbered;
        }
    }

    candidate
}

pub fn load_last_save_dir(config_dir: &Path) -> Option<PathBuf> {
    let prefs_path = config_dir.join(PREFERENCES_FILENAME);
    let raw = fs::read_to_string(prefs_path).ok()?;
    let prefs: DesktopPreferences = serde_json::from_str(&raw).ok()?;
    let dir_str = prefs.last_save_dir?;
    let dir = PathBuf::from(dir_str);
    if dir.is_dir() {
        Some(dir)
    } else {
        None
    }
}

pub fn save_last_save_dir(config_dir: &Path, saved_file_path: &Path) -> Result<(), String> {
    let Some(parent) = saved_file_path.parent() else {
        return Ok(());
    };
    if !parent.is_dir() {
        return Ok(());
    }

    fs::create_dir_all(config_dir)
        .map_err(|err| format!("Unable to create config directory: {err}"))?;

    let prefs_path = config_dir.join(PREFERENCES_FILENAME);
    let mut prefs = fs::read_to_string(&prefs_path)
        .ok()
        .and_then(|raw| serde_json::from_str::<DesktopPreferences>(&raw).ok())
        .unwrap_or_default();

    prefs.last_save_dir = Some(parent.to_string_lossy().into_owned());
    let json = serde_json::to_string_pretty(&prefs)
        .map_err(|err| format!("Unable to serialize desktop preferences: {err}"))?;

    write_raw_atomically(&prefs_path, json.as_bytes())
        .map_err(|err| format!("Unable to persist last save directory: {err}"))
}

pub fn resolve_initial_directory(
    config_dir: &Path,
    os_default_dir: Option<PathBuf>,
) -> Option<PathBuf> {
    if let Some(last_dir) = load_last_save_dir(config_dir) {
        return Some(last_dir);
    }
    os_default_dir.filter(|dir| dir.is_dir())
}

pub fn write_bytes_atomically(target: &Path, bytes: &[u8]) -> Result<SavedFileInfo, String> {
    let parent = target
        .parent()
        .filter(|p| !p.as_os_str().is_empty())
        .ok_or_else(|| "Destination path must include a parent directory".to_string())?;

    if !parent.exists() {
        fs::create_dir_all(parent).map_err(|err| {
            format!(
                "Unable to access destination directory '{}': {err}",
                parent.display()
            )
        })?;
    }

    write_raw_atomically(target, bytes)?;

    let file_name = target
        .file_name()
        .and_then(|n| n.to_str())
        .unwrap_or("download")
        .to_string();

    Ok(SavedFileInfo {
        path: target.to_string_lossy().into_owned(),
        file_name,
        bytes_written: bytes.len(),
    })
}

fn write_raw_atomically(target: &Path, bytes: &[u8]) -> Result<(), String> {
    let parent = target
        .parent()
        .filter(|p| !p.as_os_str().is_empty())
        .ok_or_else(|| "Destination path must include a parent directory".to_string())?;
    let base_name = target
        .file_name()
        .and_then(|n| n.to_str())
        .unwrap_or("file");
    let seq = TEMP_COUNTER.fetch_add(1, Ordering::Relaxed);
    let pid = std::process::id();
    let temp_path = parent.join(format!(".{base_name}.tmp-{pid}-{seq}"));

    let write_result = (|| -> Result<(), String> {
        let mut file: File = OpenOptions::new()
            .create_new(true)
            .write(true)
            .open(&temp_path)
            .map_err(|err| format!("Unable to create temporary file: {err}"))?;
        file.write_all(bytes)
            .map_err(|err| format!("Unable to write file data: {err}"))?;
        file.sync_all()
            .map_err(|err| format!("Unable to flush file data to disk: {err}"))?;
        drop(file);

        fs::rename(&temp_path, target)
            .map_err(|err| format!("Unable to save file to '{}': {err}", target.display()))?;
        Ok(())
    })();

    if write_result.is_err() {
        let _ = fs::remove_file(&temp_path);
    }

    write_result
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn make_temp_dir(label: &str) -> PathBuf {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .expect("clock")
            .as_nanos();
        let dir = std::env::temp_dir().join(format!(
            "financial_file_save_test_{label}_{}_{nanos}",
            std::process::id()
        ));
        fs::create_dir_all(&dir).expect("create temp dir");
        dir
    }

    #[test]
    fn sanitize_file_name_removes_unsafe_characters_and_preserves_valid_names() {
        assert_eq!(
            sanitize_file_name("report/2026:final?.pdf", "download.pdf"),
            "report-2026-final-.pdf"
        );
        assert_eq!(sanitize_file_name("   ", "fallback.pdf"), "fallback.pdf");
        assert_eq!(sanitize_file_name("..", "fallback.pdf"), "fallback.pdf");
        assert_eq!(
            sanitize_file_name("resumo-vendas-20261218.pdf", "download.pdf"),
            "resumo-vendas-20261218.pdf"
        );
    }

    #[test]
    fn ensure_default_extension_adds_extension_only_when_missing() {
        assert_eq!(
            ensure_default_extension("resumo-vendas", Some("PDF")),
            "resumo-vendas.pdf"
        );
        assert_eq!(
            ensure_default_extension("resumo-vendas.pdf", Some("pdf")),
            "resumo-vendas.pdf"
        );
        assert_eq!(ensure_default_extension("archive", None), "archive");
    }

    #[test]
    fn resolve_save_target_path_avoids_overwriting_when_appending_extension() {
        let root = make_temp_dir("collision");
        let existing = root.join("relatorio.pdf");
        fs::write(&existing, b"old").expect("seed existing file");

        let resolved = resolve_save_target_path(&root.join("relatorio"), Some("pdf"));
        assert_eq!(resolved, root.join("relatorio (1).pdf"));

        let explicit = resolve_save_target_path(&existing, Some("pdf"));
        assert_eq!(explicit, existing);

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn preferences_remember_last_save_directory_across_calls() {
        let root = make_temp_dir("prefs");
        let config_dir = root.join("config");
        let exports_dir = root.join("exports");
        let downloads_dir = root.join("downloads");
        fs::create_dir_all(&exports_dir).expect("create exports dir");
        fs::create_dir_all(&downloads_dir).expect("create downloads dir");

        assert_eq!(
            resolve_initial_directory(&config_dir, Some(downloads_dir.clone())),
            Some(downloads_dir)
        );

        let target_file = exports_dir.join("resumo.pdf");
        save_last_save_dir(&config_dir, &target_file).expect("save preferences");

        assert_eq!(
            resolve_initial_directory(&config_dir, None),
            Some(exports_dir.clone())
        );

        fs::remove_dir_all(&exports_dir).expect("remove exports dir");
        assert_eq!(resolve_initial_directory(&config_dir, None), None);

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn write_bytes_atomically_creates_and_replaces_target_cleanly() {
        let root = make_temp_dir("atomic");
        let target = root.join("reserva.pdf");

        let first = write_bytes_atomically(&target, b"%PDF-1.4 initial").expect("write initial");
        assert_eq!(first.file_name, "reserva.pdf");
        assert_eq!(first.bytes_written, 16);
        assert_eq!(fs::read(&target).expect("read initial"), b"%PDF-1.4 initial");

        let second =
            write_bytes_atomically(&target, b"%PDF-1.4 updated content").expect("replace");
        assert_eq!(second.bytes_written, 24);
        assert_eq!(
            fs::read(&target).expect("read updated"),
            b"%PDF-1.4 updated content"
        );

        let leftovers: Vec<_> = fs::read_dir(&root)
            .expect("list dir")
            .filter_map(Result::ok)
            .collect();
        assert_eq!(leftovers.len(), 1);

        let _ = fs::remove_dir_all(&root);
    }
}
