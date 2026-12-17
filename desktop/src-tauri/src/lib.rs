mod backend;

use backend::{BackendManager, BackendStatusPayload, DesktopPaths};
use serde::Serialize;
use std::sync::Arc;
use tauri::{Manager, RunEvent, WindowEvent};
use tauri_plugin_dialog::DialogExt;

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
fn quit_desktop_app(
    app: tauri::AppHandle,
    manager: tauri::State<'_, Arc<BackendManager>>,
) {
    manager.shutdown();
    app.exit(0);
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

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let app = tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .setup(|app| {
            let paths = resolve_desktop_paths(app.handle())?;
            let resource_dir = app.path().resource_dir().ok();
            let version = app.package_info().version.to_string();
            let manager = BackendManager::new(paths, resource_dir, version);
            manager.start_async();
            app.manage(manager);
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            get_desktop_environment,
            get_backend_status,
            retry_backend_start,
            quit_desktop_app,
            pick_backup_save_path,
            pick_backup_open_path,
            apply_staged_restore
        ])
        .build(tauri::generate_context!())
        .expect("error while building Financial System desktop shell");

    app.run(|app_handle, event| match event {
        RunEvent::WindowEvent {
            event: WindowEvent::CloseRequested { .. },
            ..
        } => {
            if let Some(manager) = app_handle.try_state::<Arc<BackendManager>>() {
                manager.shutdown();
            }
        }
        RunEvent::ExitRequested { .. } | RunEvent::Exit => {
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
