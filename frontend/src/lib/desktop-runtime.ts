export type DesktopBackendLifecycleStatus =
  | "starting"
  | "ready"
  | "error"
  | "already_running";

export interface DesktopBackendStatus {
  status: DesktopBackendLifecycleStatus;
  apiBaseUrl: string | null;
  apiToken: string | null;
  errorMessage: string | null;
  diagnostics: string | null;
  dataDir: string;
  version: string;
}

interface TauriEventPayload<T> {
  event: string;
  id: number;
  payload: T;
}

interface TauriWindow extends Window {
  __TAURI__?: {
    core?: {
      invoke?: <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
    };
    event?: {
      listen?: <T>(
        event: string,
        handler: (evt: TauriEventPayload<T>) => void
      ) => Promise<() => void>;
    };
  };
  __TAURI_INTERNALS__?: {
    invoke?: <T>(cmd: string, args?: Record<string, unknown>) => Promise<T>;
  };
}

const DEFAULT_API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");

let runtimeApiBaseUrl = DEFAULT_API_BASE_URL;
let runtimeDesktopApiToken: string | null = null;
let desktopModeActive = false;

export function isTauriRuntime(): boolean {
  if (typeof window === "undefined") return false;
  const w = window as TauriWindow;
  return Boolean(w.__TAURI__?.core?.invoke || w.__TAURI_INTERNALS__?.invoke);
}

export async function invokeTauri<T>(
  cmd: string,
  args?: Record<string, unknown>
): Promise<T> {
  if (typeof window === "undefined") {
    throw new Error("Tauri IPC is unavailable outside the browser window.");
  }
  const w = window as TauriWindow;
  const invokeFn = w.__TAURI__?.core?.invoke ?? w.__TAURI_INTERNALS__?.invoke;
  if (!invokeFn) {
    throw new Error("Tauri IPC bridge is unavailable.");
  }
  return invokeFn<T>(cmd, args);
}

export function setDesktopRuntimeConfig(
  apiBaseUrl: string | null,
  apiToken: string | null
): void {
  if (apiBaseUrl) {
    runtimeApiBaseUrl = apiBaseUrl.replace(/\/$/, "");
    desktopModeActive = true;
  } else {
    runtimeApiBaseUrl = DEFAULT_API_BASE_URL;
    desktopModeActive = false;
  }
  runtimeDesktopApiToken = apiToken || null;
}

export function getApiBaseUrl(): string {
  return runtimeApiBaseUrl;
}

export function getDesktopApiToken(): string | null {
  return runtimeDesktopApiToken;
}

export function isDesktopMode(): boolean {
  return desktopModeActive || isTauriRuntime();
}

export interface DesktopEnvironmentInfo {
  productName: string;
  version: string;
  os: string;
  arch: string;
  dataDir: string;
  databaseDir: string;
  backupsDir: string;
  logsDir: string;
  configDir: string;
}

export function getDesktopBackendStatus(): Promise<DesktopBackendStatus> {
  return invokeTauri<DesktopBackendStatus>("get_backend_status");
}

export function getDesktopEnvironmentInfo(): Promise<DesktopEnvironmentInfo> {
  return invokeTauri<DesktopEnvironmentInfo>("get_desktop_environment");
}

export function retryDesktopBackend(): Promise<void> {
  return invokeTauri<void>("retry_backend_start");
}

export function quitDesktopApp(): Promise<void> {
  return invokeTauri<void>("quit_desktop_app");
}

export function pickBackupSavePath(defaultName?: string): Promise<string | null> {
  return invokeTauri<string | null>("pick_backup_save_path", {
    defaultName: defaultName ?? null,
  });
}

export function pickBackupOpenPath(): Promise<string | null> {
  return invokeTauri<string | null>("pick_backup_open_path");
}

export interface TauriSaveFileFilter {
  name: string;
  extensions: string[];
}

export interface TauriSaveDialogRequest {
  title?: string | null;
  defaultFileName: string;
  defaultExtension?: string | null;
  filters?: TauriSaveFileFilter[];
}

export interface TauriSavedFileInfo {
  path: string;
  fileName: string;
  bytesWritten: number;
}

export function pickSaveFilePath(
  request: TauriSaveDialogRequest
): Promise<string | null> {
  return invokeTauri<string | null>("pick_save_file_path", {
    request: {
      title: request.title ?? null,
      defaultFileName: request.defaultFileName,
      defaultExtension: request.defaultExtension ?? null,
      filters: request.filters ?? [],
    },
  });
}

export function writeSavedFile(
  path: string,
  dataBase64: string
): Promise<TauriSavedFileInfo> {
  return invokeTauri<TauriSavedFileInfo>("write_saved_file", {
    path,
    dataBase64,
  });
}

export function applyStagedDesktopRestore(): Promise<DesktopBackendStatus> {
  return invokeTauri<DesktopBackendStatus>("apply_staged_restore");
}

export function openExternalUrl(url: string): Promise<void> {
  return invokeTauri<void>("open_external_url", { url });
}

export const EVENT_DESKTOP_LOGOUT_REQUESTED = "desktop://logout-requested";

export function loadDesktopSecureAuthSession(): Promise<string | null> {
  return invokeTauri<string | null>("load_secure_auth_session");
}

export function saveDesktopSecureAuthSession(
  sessionJson: string | null
): Promise<void> {
  return invokeTauri<void>("save_secure_auth_session", {
    sessionJson: sessionJson ?? null,
  });
}

export function clearDesktopSecureAuthSession(): Promise<void> {
  return invokeTauri<void>("clear_secure_auth_session");
}

export function getDesktopAutostartEnabled(): Promise<boolean> {
  return invokeTauri<boolean>("get_autostart_enabled");
}

export function setDesktopAutostartEnabled(enabled: boolean): Promise<boolean> {
  return invokeTauri<boolean>("set_autostart_enabled", { enabled });
}

export async function listenDesktopEvent<T = unknown>(
  eventName: string,
  handler: (payload: T) => void
): Promise<() => void> {
  if (typeof window === "undefined") {
    return () => {};
  }
  const w = window as TauriWindow;
  const listenFn = w.__TAURI__?.event?.listen;
  if (!listenFn) {
    return () => {};
  }
  return listenFn<T>(eventName, (evt) => {
    handler(evt.payload);
  });
}
