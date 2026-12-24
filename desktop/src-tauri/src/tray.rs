use crate::auth_store::SecureAuthStore;
use crate::backend::BackendManager;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use tauri::menu::{MenuBuilder, MenuItemBuilder};
use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
use tauri::{AppHandle, Emitter, Manager, WebviewWindow};

pub const MAIN_WINDOW_LABEL: &str = "main";
pub const TRAY_ID: &str = "financial-system-tray";

pub const MENU_ID_OPEN: &str = "tray_open_app";
pub const MENU_ID_LOGOUT: &str = "tray_logout";
pub const MENU_ID_EXIT: &str = "tray_exit_app";

pub const EVENT_TRAY_LOGOUT_REQUESTED: &str = "desktop://logout-requested";
pub const AUTOSTART_MINIMIZED_ARG: &str = "--minimized";

#[derive(Default)]
pub struct WindowLifecycleState {
    exit_requested: AtomicBool,
    was_maximized_before_hide: Mutex<bool>,
}

impl WindowLifecycleState {
    pub fn is_exit_requested(&self) -> bool {
        self.exit_requested.load(Ordering::SeqCst)
    }

    pub fn mark_exit_requested(&self) -> bool {
        !self.exit_requested.swap(true, Ordering::SeqCst)
    }

    pub fn record_pre_hide_maximized(&self, maximized: bool) {
        if let Ok(mut guard) = self.was_maximized_before_hide.lock() {
            *guard = maximized;
        }
    }

    pub fn should_restore_maximized(&self) -> bool {
        self.was_maximized_before_hide
            .lock()
            .map(|guard| *guard)
            .unwrap_or(false)
    }
}

pub fn should_start_hidden_in_tray<I, S>(args: I) -> bool
where
    I: IntoIterator<Item = S>,
    S: AsRef<str>,
{
    args.into_iter()
        .any(|arg| arg.as_ref().trim() == AUTOSTART_MINIMIZED_ARG)
}

pub fn hide_main_window_to_tray(window: &tauri::Window, lifecycle: &WindowLifecycleState) {
    let is_max = window.is_maximized().unwrap_or(false);
    lifecycle.record_pre_hide_maximized(is_max);
    let _ = window.hide();
}

pub fn restore_and_focus_main_window(app: &AppHandle) {
    let Some(window) = app.get_webview_window(MAIN_WINDOW_LABEL) else {
        return;
    };
    restore_webview_window(&window, app.try_state::<Arc<WindowLifecycleState>>().as_deref().map(Arc::as_ref));
}

fn restore_webview_window(window: &WebviewWindow, lifecycle: Option<&WindowLifecycleState>) {
    let was_minimized = window.is_minimized().unwrap_or(false);
    let was_visible = window.is_visible().unwrap_or(true);

    if !was_visible {
        let _ = window.show();
    }
    if was_minimized {
        let _ = window.unminimize();
    }

    if let Some(state) = lifecycle {
        if !was_visible && state.should_restore_maximized() && !window.is_maximized().unwrap_or(false) {
            let _ = window.maximize();
        }
    }

    let _ = window.set_focus();
}

pub fn trigger_tray_logout(app: &AppHandle) {
    if let Some(auth_store) = app.try_state::<Arc<SecureAuthStore>>() {
        let _ = auth_store.clear_session();
    }
    restore_and_focus_main_window(app);
    let _ = app.emit(EVENT_TRAY_LOGOUT_REQUESTED, ());
}

pub fn trigger_explicit_exit(app: &AppHandle) {
    let should_run = app
        .try_state::<Arc<WindowLifecycleState>>()
        .map(|state| state.mark_exit_requested())
        .unwrap_or(true);

    if !should_run {
        return;
    }

    // Explicitly remove tray icon before terminating
    let _ = app.remove_tray_by_id(TRAY_ID);

    if let Some(manager) = app.try_state::<Arc<BackendManager>>() {
        manager.shutdown();
    }

    app.exit(0);
}

pub fn setup_system_tray(app: &AppHandle) -> Result<(), String> {
    if app.tray_by_id(TRAY_ID).is_some() {
        return Ok(());
    }

    let open_item = MenuItemBuilder::with_id(MENU_ID_OPEN, "Open Application")
        .build(app)
        .map_err(|err| format!("Failed to create Open tray menu item: {err}"))?;
    let logout_item = MenuItemBuilder::with_id(MENU_ID_LOGOUT, "Logout")
        .build(app)
        .map_err(|err| format!("Failed to create Logout tray menu item: {err}"))?;
    let exit_item = MenuItemBuilder::with_id(MENU_ID_EXIT, "Exit Application")
        .build(app)
        .map_err(|err| format!("Failed to create Exit tray menu item: {err}"))?;

    let menu = MenuBuilder::new(app)
        .item(&open_item)
        .separator()
        .item(&logout_item)
        .separator()
        .item(&exit_item)
        .build()
        .map_err(|err| format!("Failed to build system tray context menu: {err}"))?;

    let mut builder = TrayIconBuilder::with_id(TRAY_ID)
        .tooltip("Financial System")
        .menu(&menu)
        .show_menu_on_left_click(false)
        .on_menu_event(|app_handle, event| match event.id().as_ref() {
            MENU_ID_OPEN => {
                restore_and_focus_main_window(app_handle);
            }
            MENU_ID_LOGOUT => {
                trigger_tray_logout(app_handle);
            }
            MENU_ID_EXIT => {
                let handle = app_handle.clone();
                std::thread::Builder::new()
                    .name("desktop-tray-exit".to_string())
                    .spawn(move || trigger_explicit_exit(&handle))
                    .ok();
            }
            _ => {}
        })
        .on_tray_icon_event(|tray, event| {
            if let TrayIconEvent::Click {
                button: MouseButton::Left,
                button_state: MouseButtonState::Up,
                ..
            } = event
            {
                restore_and_focus_main_window(tray.app_handle());
            }
        });

    if let Some(icon) = app.default_window_icon().cloned() {
        builder = builder.icon(icon);
    }

    builder
        .build(app)
        .map_err(|err| format!("Failed to initialize system tray icon: {err}"))?;

    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn exit_request_flag_is_idempotent_and_preserves_window_maximize_state() {
        let state = WindowLifecycleState::default();
        assert!(!state.is_exit_requested());
        assert!(!state.should_restore_maximized());

        state.record_pre_hide_maximized(true);
        assert!(state.should_restore_maximized());

        state.record_pre_hide_maximized(false);
        assert!(!state.should_restore_maximized());

        assert!(state.mark_exit_requested());
        assert!(state.is_exit_requested());
        // Subsequent exit calls return false so shutdown executes only once
        assert!(!state.mark_exit_requested());
    }

    #[test]
    fn detects_autostart_minimized_cli_flag() {
        assert!(!should_start_hidden_in_tray(["financial-system.exe"]));
        assert!(should_start_hidden_in_tray([
            "financial-system.exe",
            "--minimized"
        ]));
    }
}
