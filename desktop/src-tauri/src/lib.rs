mod auth_store;
mod backend;
mod external_url;
mod file_save;
mod tray;

use auth_store::SecureAuthStore;
use backend::{BackendManager, BackendStatusPayload, DesktopPaths};
use base64::engine::general_purpose::STANDARD as BASE64;
use base64::Engine;
use file_save::{
    ensure_default_extension, resolve_initial_directory, resolve_save_target_path,
    sanitize_file_name, save_last_save_dir, write_bytes_atomically, SaveDialogRequest,
    SavedFileInfo,
};
use serde::Serialize;
use std::path::PathBuf;
use std::sync::Arc;
use tauri::{Manager, RunEvent, WindowEvent};
use tauri_plugin_autostart::ManagerExt as AutostartManagerExt;
use tauri_plugin_dialog::DialogExt;
use tauri_plugin_opener::OpenerExt;
use tray::{
    hide_main_window_to_tray, restore_and_focus_main_window, setup_system_tray,
    should_start_hidden_in_tray, trigger_explicit_exit, WindowLifecycleState,
    AUTOSTART_MINIMIZED_ARG, MAIN_WINDOW_LABEL,
};

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct DesktopEnvironmentInfo {
    pub product_name: String,
    pub version: String,
    pub os: String,
    pub arch: String,
    pub data_dir: String,
    pub database_dir: String,
    pub backups_dir: String,
    pub logs_dir: String,
    pub config_dir: String,
}

fn resolve_desktop_paths(app: &tauri::AppHandle) -> Result<DesktopPaths, String> {
    let base = app
        .path()
        .app_local_data_dir()
        .or_else(|_| app.path().app_data_dir())
        .map_err(|err| format!("Unable to resolve application data directory: {err}"))?;

    DesktopPaths::from_base_dir(base)
}

#[tauri::command]
fn get_desktop_environment(
    app: tauri::AppHandle,
    manager: tauri::State<'_, Arc<BackendManager>>,
) -> Result<DesktopEnvironmentInfo, String> {
    let paths = manager.paths();
    let pkg = app.package_info();

    Ok(DesktopEnvironmentInfo {
        product_name: pkg.name.clone(),
        version: pkg.version.to_string(),
        os: std::env::consts::OS.to_string(),
        arch: std::env::consts::ARCH.to_string(),
        data_dir: paths.data_dir.to_string_lossy().into_owned(),
        database_dir: paths.database_dir.to_string_lossy().into_owned(),
        backups_dir: paths.backups_dir.to_string_lossy().into_owned(),
        logs_dir: paths.logs_dir.to_string_lossy().into_owned(),
        config_dir: paths.config_dir.to_string_lossy().into_owned(),
    })
}

#[tauri::command]
fn get_backend_status(manager: tauri::State<'_, Arc<BackendManager>>) -> BackendStatusPayload {
    manager.status_payload()
}

#[tauri::command]
fn retry_backend_start(manager: tauri::State<'_, Arc<BackendManager>>) -> Result<(), String> {
    manager.inner().retry_async()
}

#[tauri::command]
fn quit_desktop_app(app: tauri::AppHandle) {
    let handle = app.clone();
    std::thread::Builder::new()
        .name("desktop-quit-cmd".to_string())
        .spawn(move || trigger_explicit_exit(&handle))
        .ok();
}

#[tauri::command]
fn restore_main_window(app: tauri::AppHandle) {
    restore_and_focus_main_window(&app);
}

#[tauri::command]
fn load_secure_auth_session(
    store: tauri::State<'_, Arc<SecureAuthStore>>,
) -> Result<Option<String>, String> {
    store.load_session()
}

#[tauri::command]
fn save_secure_auth_session(
    store: tauri::State<'_, Arc<SecureAuthStore>>,
    session_json: Option<String>,
) -> Result<(), String> {
    store.save_session(session_json)
}

#[tauri::command]
fn clear_secure_auth_session(
    store: tauri::State<'_, Arc<SecureAuthStore>>,
) -> Result<(), String> {
    store.clear_session()
}

#[tauri::command]
fn get_autostart_enabled(app: tauri::AppHandle) -> Result<bool, String> {
    app.autolaunch()
        .is_enabled()
        .map_err(|err| format!("Unable to read Windows startup configuration: {err}"))
}

#[tauri::command]
fn set_autostart_enabled(app: tauri::AppHandle, enabled: bool) -> Result<bool, String> {
    let autolaunch = app.autolaunch();
    if enabled {
        autolaunch
            .enable()
            .map_err(|err| format!("Unable to enable Windows automatic startup: {err}"))?;
    } else {
        let is_currently_enabled = autolaunch.is_enabled().unwrap_or(false);
        if is_currently_enabled {
            autolaunch
                .disable()
                .map_err(|err| format!("Unable to disable Windows automatic startup: {err}"))?;
        }
    }
    autolaunch
        .is_enabled()
        .map_err(|err| format!("Unable to verify Windows startup configuration: {err}"))
}

#[tauri::command]
async fn pick_backup_save_path(
    app: tauri::AppHandle,
    manager: tauri::State<'_, Arc<BackendManager>>,
    default_name: Option<String>,
) -> Result<Option<String>, String> {
    let initial_dir = manager.paths().backups_dir.clone();
    let file_name = default_name.unwrap_or_else(|| "financial-backup.zip".to_string());

    tauri::async_runtime::spawn_blocking(move || {
        let picked = app
            .dialog()
            .file()
            .set_title("Save Financial System Backup")
            .set_directory(&initial_dir)
            .set_file_name(&file_name)
            .add_filter("Financial Backup", &["zip"])
            .blocking_save_file();
        Ok(picked.map(|p| p.to_string()))
    })
    .await
    .map_err(|err| format!("Save dialog failed: {err}"))?
}

#[tauri::command]
async fn pick_backup_open_path(
    app: tauri::AppHandle,
    manager: tauri::State<'_, Arc<BackendManager>>,
) -> Result<Option<String>, String> {
    let initial_dir = manager.paths().backups_dir.clone();

    tauri::async_runtime::spawn_blocking(move || {
        let picked = app
            .dialog()
            .file()
            .set_title("Select Financial System Backup")
            .set_directory(&initial_dir)
            .add_filter("Financial Backup", &["zip"])
            .blocking_pick_file();
        Ok(picked.map(|p| p.to_string()))
    })
    .await
    .map_err(|err| format!("Open dialog failed: {err}"))?
}

#[tauri::command]
async fn apply_staged_restore(
    manager: tauri::State<'_, Arc<BackendManager>>,
) -> Result<BackendStatusPayload, String> {
    let mgr = Arc::clone(manager.inner());
    tauri::async_runtime::spawn_blocking(move || mgr.apply_staged_restore())
        .await
        .map_err(|err| format!("Restore worker failed: {err}"))?
}

#[tauri::command]
async fn pick_save_file_path(
    app: tauri::AppHandle,
    manager: tauri::State<'_, Arc<BackendManager>>,
    request: SaveDialogRequest,
) -> Result<Option<String>, String> {
    let os_fallback = app
        .path()
        .download_dir()
        .or_else(|_| app.path().document_dir())
        .or_else(|_| app.path().home_dir())
        .ok();
    let initial_dir = resolve_initial_directory(&manager.paths().config_dir, os_fallback);
    let sanitized = sanitize_file_name(&request.default_file_name, "download");
    let default_name = ensure_default_extension(&sanitized, request.default_extension.as_deref());
    let title = request
        .title
        .filter(|t| !t.trim().is_empty())
        .unwrap_or_else(|| "Save File".to_string());
    let default_ext = request.default_extension.clone();
    let filters = request.filters;

    tauri::async_runtime::spawn_blocking(move || {
        let mut dialog = app
            .dialog()
            .file()
            .set_title(&title)
            .set_file_name(&default_name);

        if let Some(dir) = initial_dir {
            dialog = dialog.set_directory(&dir);
        }

        for filter in &filters {
            let exts: Vec<&str> = filter
                .extensions
                .iter()
                .map(|e| e.trim().trim_start_matches('.'))
                .filter(|e| !e.is_empty())
                .collect();
            if !exts.is_empty() {
                dialog = dialog.add_filter(&filter.name, &exts);
            }
        }

        let picked = dialog.blocking_save_file();
        Ok(picked.map(|p| {
            let raw_path = PathBuf::from(p.to_string());
            resolve_save_target_path(&raw_path, default_ext.as_deref())
                .to_string_lossy()
                .into_owned()
        }))
    })
    .await
    .map_err(|err| format!("Save dialog failed: {err}"))?
}

#[tauri::command]
async fn write_saved_file(
    manager: tauri::State<'_, Arc<BackendManager>>,
    path: String,
    data_base64: String,
) -> Result<SavedFileInfo, String> {
    let target = PathBuf::from(path.trim());
    if path.trim().is_empty() {
        return Err("Destination path is required".to_string());
    }
    let bytes = BASE64
        .decode(data_base64.trim())
        .map_err(|err| format!("Invalid file payload: {err}"))?;
    let config_dir = manager.paths().config_dir.clone();

    tauri::async_runtime::spawn_blocking(move || {
        let info = write_bytes_atomically(&target, &bytes)?;
        let _ = save_last_save_dir(&config_dir, &target);
        Ok(info)
    })
    .await
    .map_err(|err| format!("File write worker failed: {err}"))?
}

#[tauri::command]
async fn open_external_url(app: tauri::AppHandle, url: String) -> Result<(), String> {
    let validated = external_url::validate_external_url(&url)?;
    let redacted = external_url::redact_url_for_log(&url);

    tauri::async_runtime::spawn_blocking(move || {
        app.opener()
            .open_url(validated, None::<&str>)
            .map_err(|err| {
                eprintln!("[desktop] Failed to open external URL ({redacted}): {err}");
                "Unable to open the link in the system browser or WhatsApp application."
                    .to_string()
            })
    })
    .await
    .map_err(|err| {
        eprintln!("[desktop] External URL opener task failed: {err}");
        "Unable to open the link in the system browser or WhatsApp application.".to_string()
    })?
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let app = tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|app, _argv, _cwd| {
            restore_and_focus_main_window(app);
        }))
        .plugin(tauri_plugin_autostart::init(
            tauri_plugin_autostart::MacosLauncher::LaunchAgent,
            Some(vec![AUTOSTART_MINIMIZED_ARG]),
        ))
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_opener::init())
        .on_window_event(|window, event| {
            if window.label() != MAIN_WINDOW_LABEL {
                return;
            }
            if let WindowEvent::CloseRequested { api, .. } = event {
                let exit_requested = window
                    .app_handle()
                    .try_state::<Arc<WindowLifecycleState>>()
                    .map(|state| state.is_exit_requested())
                    .unwrap_or(false);

                if !exit_requested {
                    api.prevent_close();
                    if let Some(lifecycle) = window
                        .app_handle()
                        .try_state::<Arc<WindowLifecycleState>>()
                    {
                        hide_main_window_to_tray(window, &lifecycle);
                    } else {
                        let _ = window.hide();
                    }
                }
            }
        })
        .setup(|app| {
            let paths = resolve_desktop_paths(app.handle())?;
            let resource_dir = app.path().resource_dir().ok();
            let version = app.package_info().version.to_string();
            let manager = BackendManager::new(paths, resource_dir, version);
            manager.start_async();

            let auth_store = Arc::new(SecureAuthStore::default());
            let lifecycle_state = Arc::new(WindowLifecycleState::default());

            app.manage(manager);
            app.manage(auth_store);
            app.manage(Arc::clone(&lifecycle_state));

            setup_system_tray(app.handle())
                .map_err(|err| -> Box<dyn std::error::Error> { err.into() })?;

            if should_start_hidden_in_tray(std::env::args()) {
                if let Some(main_win) = app.get_webview_window(MAIN_WINDOW_LABEL) {
                    let is_max = main_win.is_maximized().unwrap_or(false);
                    lifecycle_state.record_pre_hide_maximized(is_max);
                    let _ = main_win.hide();
                }
            }

            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            get_desktop_environment,
            get_backend_status,
            retry_backend_start,
            quit_desktop_app,
            restore_main_window,
            load_secure_auth_session,
            save_secure_auth_session,
            clear_secure_auth_session,
            get_autostart_enabled,
            set_autostart_enabled,
            pick_backup_save_path,
            pick_backup_open_path,
            pick_save_file_path,
            write_saved_file,
            apply_staged_restore,
            open_external_url
        ])
        .build(tauri::generate_context!())
        .expect("error while building Financial System desktop shell");

    app.run(|app_handle, event| match event {
        RunEvent::ExitRequested { api, code, .. } => {
            let explicit_exit = app_handle
                .try_state::<Arc<WindowLifecycleState>>()
                .map(|state| state.is_exit_requested())
                .unwrap_or(false);

            // Prevent accidental termination when all windows are hidden unless
            // explicit Exit Application or OS shutdown (code.is_none() / explicit) occurs.
            if !explicit_exit && code.is_none() {
                api.prevent_exit();
                return;
            }

            if let Some(manager) = app_handle.try_state::<Arc<BackendManager>>() {
                manager.shutdown();
            }
        }
        RunEvent::Exit => {
            if let Some(manager) = app_handle.try_state::<Arc<BackendManager>>() {
                manager.shutdown();
            }
        }
        _ => {}
    });
}

#[cfg(test)]
mod tests {
    use super::DesktopEnvironmentInfo;

    #[test]
    fn desktop_environment_serializes_with_camel_case_keys() {
        let info = DesktopEnvironmentInfo {
            product_name: "Financial System".to_string(),
            version: "0.1.0".to_string(),
            os: "windows".to_string(),
            arch: "x86_64".to_string(),
            data_dir: "C:/Data".to_string(),
            database_dir: "C:/Data/database".to_string(),
            backups_dir: "C:/Data/backups".to_string(),
            logs_dir: "C:/Data/logs".to_string(),
            config_dir: "C:/Data/config".to_string(),
        };
        let json = serde_json::to_string(&info).expect("serialize DesktopEnvironmentInfo");
        assert!(json.contains("\"productName\":\"Financial System\""));
        assert!(json.contains("\"databaseDir\":\"C:/Data/database\""));
    }
}
