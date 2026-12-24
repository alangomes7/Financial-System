use base64::engine::general_purpose::STANDARD as BASE64;
use base64::Engine;
use serde::{Deserialize, Serialize};
use std::fs::{self, File, OpenOptions, TryLockError};
use std::io::{Read, Write};
use std::net::{SocketAddr, TcpListener, TcpStream};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

#[cfg(target_os = "windows")]
use std::os::windows::process::CommandExt;

#[cfg(target_os = "windows")]
const CREATE_NO_WINDOW: u32 = 0x0800_0000;

const MAX_LOG_SIZE_BYTES: u64 = 5 * 1024 * 1024;
const HEALTH_POLL_TIMEOUT: Duration = Duration::from_secs(45);
const HEALTH_POLL_INTERVAL: Duration = Duration::from_millis(250);
const SHUTDOWN_WAIT_TIMEOUT: Duration = Duration::from_secs(10);
const MAX_PORT_ATTEMPTS: usize = 3;
const STAGED_RESTORE_FILENAME: &str = ".staged-restore.db";

#[derive(Debug, Clone)]
pub struct DesktopPaths {
    pub data_dir: PathBuf,
    pub database_dir: PathBuf,
    pub backups_dir: PathBuf,
    pub logs_dir: PathBuf,
    pub config_dir: PathBuf,
    pub storage_dir: PathBuf,
    pub db_file: PathBuf,
    pub log_file: PathBuf,
    pub lock_file: PathBuf,
    pub secrets_file: PathBuf,
}

impl DesktopPaths {
    pub fn from_base_dir(base: PathBuf) -> Result<Self, String> {
        let database_dir = base.join("database");
        let backups_dir = base.join("backups");
        let logs_dir = base.join("logs");
        let config_dir = base.join("config");
        let storage_dir = base.join("storage");

        for dir in [&base, &database_dir, &backups_dir, &logs_dir, &config_dir, &storage_dir] {
            fs::create_dir_all(dir)
                .map_err(|err| format!("Unable to create directory '{}': {err}", dir.display()))?;
            restrict_dir_permissions(dir);
        }

        Ok(Self {
            db_file: database_dir.join("financial.db"),
            log_file: logs_dir.join("backend.log"),
            lock_file: base.join("desktop.lock"),
            secrets_file: config_dir.join("secrets.json"),
            data_dir: base,
            database_dir,
            backups_dir,
            logs_dir,
            config_dir,
            storage_dir,
        })
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct InstallationSecrets {
    jwt_secret: String,
    whatsapp_encryption_key: String,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct BackendStatusPayload {
    pub status: String,
    pub api_base_url: Option<String>,
    pub api_token: Option<String>,
    pub error_message: Option<String>,
    pub diagnostics: Option<String>,
    pub data_dir: String,
    pub version: String,
}

#[derive(Debug, Clone)]
enum LifecycleState {
    Starting,
    Ready {
        port: u16,
        api_base_url: String,
        api_token: String,
    },
    Error {
        message: String,
        diagnostics: Option<String>,
    },
    AlreadyRunning,
}

struct RuntimeHandles {
    state: LifecycleState,
    child: Option<Child>,
    lock_handle: Option<File>,
    starting_in_progress: bool,
    shutting_down: bool,
}

pub struct BackendManager {
    paths: DesktopPaths,
    resource_dir: Option<PathBuf>,
    version: String,
    runtime: Mutex<RuntimeHandles>,
}

impl BackendManager {
    pub fn new(paths: DesktopPaths, resource_dir: Option<PathBuf>, version: String) -> Arc<Self> {
        Arc::new(Self {
            paths,
            resource_dir,
            version,
            runtime: Mutex::new(RuntimeHandles {
                state: LifecycleState::Starting,
                child: None,
                lock_handle: None,
                starting_in_progress: false,
                shutting_down: false,
            }),
        })
    }

    pub fn paths(&self) -> &DesktopPaths {
        &self.paths
    }

    pub fn status_payload(&self) -> BackendStatusPayload {
        let guard = self.runtime.lock().expect("backend runtime mutex poisoned");
        let data_dir = self.paths.data_dir.to_string_lossy().into_owned();
        let version = self.version.clone();

        match &guard.state {
            LifecycleState::Starting => BackendStatusPayload {
                status: "starting".to_string(),
                api_base_url: None,
                api_token: None,
                error_message: None,
                diagnostics: None,
                data_dir,
                version,
            },
            LifecycleState::Ready {
                api_base_url,
                api_token,
                ..
            } => BackendStatusPayload {
                status: "ready".to_string(),
                api_base_url: Some(api_base_url.clone()),
                api_token: Some(api_token.clone()),
                error_message: None,
                diagnostics: None,
                data_dir,
                version,
            },
            LifecycleState::Error {
                message,
                diagnostics,
            } => BackendStatusPayload {
                status: "error".to_string(),
                api_base_url: None,
                api_token: None,
                error_message: Some(message.clone()),
                diagnostics: diagnostics.clone(),
                data_dir,
                version,
            },
            LifecycleState::AlreadyRunning => BackendStatusPayload {
                status: "already_running".to_string(),
                api_base_url: None,
                api_token: None,
                error_message: Some(
                    "Another Financial System instance is already running with this data folder."
                        .to_string(),
                ),
                diagnostics: None,
                data_dir,
                version,
            },
        }
    }

    pub fn start_async(self: &Arc<Self>) {
        {
            let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
            if guard.starting_in_progress || guard.shutting_down {
                return;
            }
            if matches!(
                guard.state,
                LifecycleState::Ready { .. } | LifecycleState::AlreadyRunning
            ) {
                return;
            }
            guard.starting_in_progress = true;
            guard.state = LifecycleState::Starting;
        }

        let manager = Arc::clone(self);
        std::thread::Builder::new()
            .name("backend-starter".to_string())
            .spawn(move || manager.start_blocking())
            .expect("failed to spawn backend starter thread");
    }

    pub fn retry_async(self: &Arc<Self>) -> Result<(), String> {
        {
            let guard = self.runtime.lock().expect("backend runtime mutex poisoned");
            if guard.starting_in_progress {
                return Ok(());
            }
            if matches!(guard.state, LifecycleState::AlreadyRunning) {
                return Err(
                    "Another Financial System instance is already running.".to_string(),
                );
            }
        }
        self.start_async();
        Ok(())
    }

    fn start_blocking(&self) {
        if let Err(err) = self.ensure_instance_lock() {
            let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
            guard.starting_in_progress = false;
            match err {
                LockAcquireOutcome::AlreadyRunning => {
                    guard.state = LifecycleState::AlreadyRunning;
                }
                LockAcquireOutcome::Failed(msg) => {
                    guard.state = LifecycleState::Error {
                        message: msg,
                        diagnostics: None,
                    };
                }
            }
            return;
        }

        let secrets = match load_or_create_secrets(&self.paths.secrets_file) {
            Ok(s) => s,
            Err(err) => {
                self.set_error(
                    format!("Failed to initialize local security configuration: {err}"),
                    None,
                );
                return;
            }
        };

        let (java_exe, backend_jar) = match resolve_runtime_binaries(self.resource_dir.as_deref()) {
            Ok(pair) => pair,
            Err(err) => {
                self.set_error(err, None);
                return;
            }
        };

        let api_token = match generate_hex_token(32) {
            Ok(tok) => tok,
            Err(err) => {
                self.set_error(format!("Failed to generate local API token: {err}"), None);
                return;
            }
        };

        let mut last_error: Option<(String, Option<String>)> = None;

        for attempt in 1..=MAX_PORT_ATTEMPTS {
            {
                let guard = self.runtime.lock().expect("backend runtime mutex poisoned");
                if guard.shutting_down {
                    return;
                }
            }

            let port = match allocate_free_local_port() {
                Ok(p) => p,
                Err(err) => {
                    last_error = Some((format!("Unable to allocate a local port: {err}"), None));
                    continue;
                }
            };

            let spawn_res = self.spawn_backend_process(
                &java_exe,
                &backend_jar,
                port,
                &api_token,
                &secrets,
            );
            let child = match spawn_res {
                Ok(c) => c,
                Err(err) => {
                    last_error = Some((format!("Unable to start local backend service: {err}"), None));
                    break;
                }
            };

            {
                let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
                if guard.shutting_down {
                    let mut orphan = child;
                    let _ = orphan.kill();
                    let _ = orphan.wait();
                    guard.starting_in_progress = false;
                    return;
                }
                guard.child = Some(child);
            }

            match self.wait_for_health(port) {
                HealthOutcome::Ready => {
                    let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
                    guard.starting_in_progress = false;
                    if !guard.shutting_down {
                        guard.state = LifecycleState::Ready {
                            port,
                            api_base_url: format!("http://127.0.0.1:{port}"),
                            api_token,
                        };
                    }
                    return;
                }
                HealthOutcome::EarlyExit(status_desc) => {
                    let tail = read_sanitized_log_tail(&self.paths.log_file, 45, &api_token);
                    let looks_like_port_conflict = tail
                        .as_deref()
                        .map(|text| {
                            text.contains("PortInUseException")
                                || text.contains("Address already in use")
                        })
                        .unwrap_or(false);

                    last_error = Some((
                        format!("Local backend exited unexpectedly ({status_desc})."),
                        tail,
                    ));

                    if looks_like_port_conflict && attempt < MAX_PORT_ATTEMPTS {
                        continue;
                    }
                    break;
                }
                HealthOutcome::TimedOut => {
                    let tail = read_sanitized_log_tail(&self.paths.log_file, 45, &api_token);
                    self.kill_child_if_running();
                    last_error = Some((
                        "Local backend did not respond within 45 seconds.".to_string(),
                        tail,
                    ));
                    break;
                }
                HealthOutcome::Cancelled => {
                    self.kill_child_if_running();
                    let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
                    guard.starting_in_progress = false;
                    return;
                }
            }
        }

        let (message, diagnostics) = last_error.unwrap_or_else(|| {
            (
                "Unable to start the local backend service.".to_string(),
                read_sanitized_log_tail(&self.paths.log_file, 45, &api_token),
            )
        });
        self.set_error(message, diagnostics);
    }

    fn set_error(&self, message: String, diagnostics: Option<String>) {
        let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
        guard.starting_in_progress = false;
        guard.state = LifecycleState::Error {
            message,
            diagnostics,
        };
    }

    fn ensure_instance_lock(&self) -> Result<(), LockAcquireOutcome> {
        let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
        if guard.lock_handle.is_some() {
            return Ok(());
        }
        let file = try_acquire_instance_lock(&self.paths.lock_file)?;
        guard.lock_handle = Some(file);
        Ok(())
    }

    fn spawn_backend_process(
        &self,
        java_exe: &Path,
        backend_jar: &Path,
        port: u16,
        api_token: &str,
        secrets: &InstallationSecrets,
    ) -> Result<Child, String> {
        rotate_log_if_oversized(&self.paths.log_file);

        let stdout_file = OpenOptions::new()
            .create(true)
            .append(true)
            .open(&self.paths.log_file)
            .map_err(|err| format!("Unable to open log file '{}': {err}", self.paths.log_file.display()))?;
        let stderr_file = stdout_file
            .try_clone()
            .map_err(|err| format!("Unable to clone log file handle: {err}"))?;

        let bootstrap_env = load_admin_bootstrap_env(&self.paths.config_dir, self.resource_dir.as_deref());

        let mut cmd = Command::new(java_exe);
        cmd.arg("--enable-native-access=ALL-UNNAMED")
            .arg("-Xms64m")
            .arg("-Xmx512m")
            .arg("-jar")
            .arg(backend_jar)
            .env("SPRING_PROFILES_ACTIVE", "desktop")
            .env("SERVER_ADDRESS", "127.0.0.1")
            .env("SERVER_PORT", port.to_string())
            .env(
                "APP_DESKTOP_DB_PATH",
                self.paths.db_file.to_string_lossy().as_ref(),
            )
            .env(
                "APP_DESKTOP_BACKUPS_DIR",
                self.paths.backups_dir.to_string_lossy().as_ref(),
            )
            .env(
                "APP_STORAGE_LOCAL_BASE_DIR",
                self.paths.storage_dir.to_string_lossy().as_ref(),
            )
            .env("APP_DESKTOP_VERSION", &self.version)
            .env("APP_DESKTOP_API_TOKEN", api_token)
            .env("APP_AUTH_JWT_SECRET", &secrets.jwt_secret)
            .env(
                "APP_WHATSAPP_ENCRYPTION_KEY",
                &secrets.whatsapp_encryption_key,
            )
            .env("APP_NOTIFICATIONS_PROVIDER", "MOCK")
            .stdin(Stdio::null())
            .stdout(Stdio::from(stdout_file))
            .stderr(Stdio::from(stderr_file));

        for (key, value) in &bootstrap_env {
            cmd.env(key, value);
        }

        #[cfg(target_os = "windows")]
        cmd.creation_flags(CREATE_NO_WINDOW);

        cmd.spawn()
            .map_err(|err| format!("Failed to spawn '{}': {err}", java_exe.display()))
    }

    fn wait_for_health(&self, port: u16) -> HealthOutcome {
        let deadline = Instant::now() + HEALTH_POLL_TIMEOUT;

        loop {
            {
                let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
                if guard.shutting_down {
                    return HealthOutcome::Cancelled;
                }
                if let Some(child) = guard.child.as_mut() {
                    match child.try_wait() {
                        Ok(Some(status)) => {
                            guard.child = None;
                            return HealthOutcome::EarlyExit(status.to_string());
                        }
                        Ok(None) => {}
                        Err(err) => {
                            guard.child = None;
                            return HealthOutcome::EarlyExit(format!("wait error: {err}"));
                        }
                    }
                }
            }

            if probe_health_up(port) {
                return HealthOutcome::Ready;
            }

            if Instant::now() >= deadline {
                return HealthOutcome::TimedOut;
            }

            std::thread::sleep(HEALTH_POLL_INTERVAL);
        }
    }

    fn kill_child_if_running(&self) {
        let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
        if let Some(mut child) = guard.child.take() {
            let _ = child.kill();
            let _ = child.wait();
        }
    }

    pub fn shutdown(&self) {
        self.stop_backend_process(true);
    }

    fn shutdown_for_restart(&self) {
        self.stop_backend_process(false);
        let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
        guard.shutting_down = false;
        guard.starting_in_progress = false;
    }

    fn stop_backend_process(&self, release_lock: bool) {
        let (maybe_endpoint, mut maybe_child) = {
            let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
            guard.shutting_down = true;
            let endpoint = match &guard.state {
                LifecycleState::Ready {
                    port, api_token, ..
                } => Some((*port, api_token.clone())),
                _ => None,
            };
            let child = guard.child.take();
            (endpoint, child)
        };

        if let Some(ref mut child) = maybe_child {
            if let Some((port, token)) = maybe_endpoint {
                let _ = send_local_shutdown(port, &token);
            }

            let deadline = Instant::now() + SHUTDOWN_WAIT_TIMEOUT;
            let mut exited = false;
            while Instant::now() < deadline {
                match child.try_wait() {
                    Ok(Some(_)) => {
                        exited = true;
                        break;
                    }
                    Ok(None) => std::thread::sleep(Duration::from_millis(150)),
                    Err(_) => break,
                }
            }

            if !exited {
                let _ = child.kill();
                let _ = child.wait();
            }
        }

        if release_lock {
            let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
            guard.lock_handle = None;
        }
    }

    pub fn apply_staged_restore(&self) -> Result<BackendStatusPayload, String> {
        let staged_path = self.paths.backups_dir.join(STAGED_RESTORE_FILENAME);
        let meta = fs::metadata(&staged_path).map_err(|err| {
            format!(
                "Staged restore database was not found at '{}': {err}",
                staged_path.display()
            )
        })?;
        if meta.len() == 0 {
            return Err("Staged restore database is empty.".to_string());
        }

        self.shutdown_for_restart();

        if let Err(swap_err) = swap_staged_database(&self.paths) {
            {
                let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
                guard.starting_in_progress = true;
                guard.state = LifecycleState::Starting;
            }
            self.start_blocking();
            return Err(swap_err);
        }

        {
            let mut guard = self.runtime.lock().expect("backend runtime mutex poisoned");
            guard.starting_in_progress = true;
            guard.state = LifecycleState::Starting;
        }
        self.start_blocking();

        let payload = self.status_payload();
        if payload.status != "ready" {
            return Err(payload
                .error_message
                .unwrap_or_else(|| "Failed to restart backend after database restore.".to_string()));
        }
        Ok(payload)
    }
}

pub(crate) fn swap_staged_database(paths: &DesktopPaths) -> Result<(), String> {
    let staged_path = paths.backups_dir.join(STAGED_RESTORE_FILENAME);
    if !staged_path.is_file() {
        return Err(format!(
            "Staged restore file missing: {}",
            staged_path.display()
        ));
    }

    for suffix in ["-wal", "-shm"] {
        let sidecar = PathBuf::from(format!("{}{}", paths.db_file.display(), suffix));
        if sidecar.exists() {
            fs::remove_file(&sidecar).map_err(|err| {
                format!(
                    "Unable to remove SQLite journal file '{}': {err}",
                    sidecar.display()
                )
            })?;
        }
    }

    let pre_restore_path = paths.db_file.with_extension("db.pre-restore");
    if pre_restore_path.exists() {
        let _ = fs::remove_file(&pre_restore_path);
    }

    let had_existing_db = paths.db_file.exists();
    if had_existing_db {
        fs::rename(&paths.db_file, &pre_restore_path).map_err(|err| {
            format!(
                "Unable to move existing database before restore: {err}"
            )
        })?;
    }

    if let Err(copy_err) = fs::copy(&staged_path, &paths.db_file) {
        if had_existing_db && pre_restore_path.exists() {
            let _ = fs::rename(&pre_restore_path, &paths.db_file);
        }
        return Err(format!("Unable to copy restored database: {copy_err}"));
    }

    let _ = fs::remove_file(&staged_path);
    if pre_restore_path.exists() {
        let _ = fs::remove_file(&pre_restore_path);
    }

    Ok(())
}

#[derive(Debug)]
pub(crate) enum LockAcquireOutcome {
    AlreadyRunning,
    Failed(String),
}

enum HealthOutcome {
    Ready,
    EarlyExit(String),
    TimedOut,
    Cancelled,
}

pub(crate) fn try_acquire_instance_lock(lock_path: &Path) -> Result<File, LockAcquireOutcome> {
    let mut file = OpenOptions::new()
        .create(true)
        .read(true)
        .write(true)
        .truncate(false)
        .open(lock_path)
        .map_err(|err| {
            LockAcquireOutcome::Failed(format!(
                "Unable to open instance lock file '{}': {err}",
                lock_path.display()
            ))
        })?;

    match file.try_lock() {
        Ok(()) => {
            let _ = file.set_len(0);
            let _ = writeln!(file, "pid={}", std::process::id());
            let _ = file.flush();
            Ok(file)
        }
        Err(TryLockError::WouldBlock) => Err(LockAcquireOutcome::AlreadyRunning),
        Err(TryLockError::Error(err)) => Err(LockAcquireOutcome::Failed(format!(
            "Unable to lock instance file '{}': {err}",
            lock_path.display()
        ))),
    }
}

pub fn allocate_free_local_port() -> Result<u16, String> {
    let listener = TcpListener::bind("127.0.0.1:0")
        .map_err(|err| format!("failed to bind ephemeral loopback port: {err}"))?;
    let port = listener
        .local_addr()
        .map_err(|err| format!("failed to inspect local address: {err}"))?
        .port();
    drop(listener);
    Ok(port)
}

fn generate_base64_secret(num_bytes: usize) -> Result<String, String> {
    let mut buf = vec![0u8; num_bytes];
    getrandom::fill(&mut buf).map_err(|err| format!("CSPRNG failure: {err}"))?;
    Ok(BASE64.encode(&buf))
}

fn generate_hex_token(num_bytes: usize) -> Result<String, String> {
    let mut buf = vec![0u8; num_bytes];
    getrandom::fill(&mut buf).map_err(|err| format!("CSPRNG failure: {err}"))?;
    let mut hex = String::with_capacity(num_bytes * 2);
    for b in buf {
        use std::fmt::Write;
        let _ = write!(&mut hex, "{b:02x}");
    }
    Ok(hex)
}

fn load_or_create_secrets(path: &Path) -> Result<InstallationSecrets, String> {
    if path.exists() {
        restrict_file_permissions(path);
        let raw = fs::read_to_string(path)
            .map_err(|err| format!("Unable to read '{}': {err}", path.display()))?;
        if let Ok(parsed) = serde_json::from_str::<InstallationSecrets>(&raw) {
            if !parsed.jwt_secret.is_empty() && !parsed.whatsapp_encryption_key.is_empty() {
                return Ok(parsed);
            }
        }
    }

    let secrets = InstallationSecrets {
        jwt_secret: generate_base64_secret(32)?,
        whatsapp_encryption_key: generate_base64_secret(32)?,
    };

    let json = serde_json::to_string_pretty(&secrets)
        .map_err(|err| format!("Unable to serialize installation secrets: {err}"))?;
    fs::write(path, json).map_err(|err| format!("Unable to write '{}': {err}", path.display()))?;
    restrict_file_permissions(path);
    Ok(secrets)
}

#[cfg(unix)]
fn restrict_dir_permissions(dir: &Path) {
    use std::os::unix::fs::PermissionsExt;
    let _ = fs::set_permissions(dir, fs::Permissions::from_mode(0o700));
}

#[cfg(not(unix))]
fn restrict_dir_permissions(_dir: &Path) {}

#[cfg(unix)]
fn restrict_file_permissions(file: &Path) {
    use std::os::unix::fs::PermissionsExt;
    let _ = fs::set_permissions(file, fs::Permissions::from_mode(0o600));
}

#[cfg(not(unix))]
fn restrict_file_permissions(_file: &Path) {}

const ADMIN_BOOTSTRAP_KEYS: [&str; 4] = [
    "APP_ADMIN_BOOTSTRAP_ENABLED",
    "APP_ADMIN_BOOTSTRAP_NAME",
    "APP_ADMIN_BOOTSTRAP_EMAIL",
    "APP_ADMIN_BOOTSTRAP_PASSWORD",
];

fn parse_bootstrap_env_file(path: &Path) -> Vec<(String, String)> {
    let Ok(raw) = fs::read_to_string(path) else {
        return Vec::new();
    };
    let mut entries = Vec::new();
    for line in raw.lines() {
        let trimmed = line.trim().trim_start_matches('\u{feff}');
        if trimmed.is_empty() || trimmed.starts_with('#') {
            continue;
        }
        let Some((k, v)) = trimmed.split_once('=') else {
            continue;
        };
        let key = k.trim();
        if ADMIN_BOOTSTRAP_KEYS.contains(&key) {
            let value = v.trim();
            if !value.is_empty() {
                entries.push((key.to_string(), value.to_string()));
            }
        }
    }
    entries
}

fn resolve_bootstrap_env_from_sources(
    process_vars: &[(String, String)],
    config_file: &Path,
    resource_files: &[PathBuf],
) -> Vec<(String, String)> {
    let mut resolved = std::collections::HashMap::<String, String>::new();

    // Lowest precedence: bundled resources/bootstrap.env
    for file in resource_files.iter().rev() {
        for (k, v) in parse_bootstrap_env_file(file) {
            resolved.insert(k, v);
        }
    }

    // Middle precedence: per-user config/bootstrap.env
    for (k, v) in parse_bootstrap_env_file(config_file) {
        resolved.insert(k, v);
    }

    // Highest precedence: explicit process environment variables
    for (k, v) in process_vars {
        if ADMIN_BOOTSTRAP_KEYS.contains(&k.as_str()) && !v.trim().is_empty() {
            resolved.insert(k.clone(), v.trim().to_string());
        }
    }

    let mut out = Vec::new();
    for key in ADMIN_BOOTSTRAP_KEYS {
        if let Some(val) = resolved.get(key) {
            out.push((key.to_string(), val.clone()));
        }
    }
    out
}

fn load_admin_bootstrap_env(config_dir: &Path, resource_dir: Option<&Path>) -> Vec<(String, String)> {
    let process_vars: Vec<(String, String)> = ADMIN_BOOTSTRAP_KEYS
        .iter()
        .filter_map(|key| std::env::var(key).ok().map(|v| ((*key).to_string(), v)))
        .collect();

    let mut resource_files = Vec::new();
    if let Some(dir) = resource_dir {
        resource_files.push(dir.join("resources").join("bootstrap.env"));
        resource_files.push(dir.join("bootstrap.env"));
    }
    resource_files.push(
        PathBuf::from(env!("CARGO_MANIFEST_DIR"))
            .join("resources")
            .join("bootstrap.env"),
    );

    let config_file = config_dir.join("bootstrap.env");
    resolve_bootstrap_env_from_sources(&process_vars, &config_file, &resource_files)
}

pub fn resolve_runtime_binaries(resource_dir: Option<&Path>) -> Result<(PathBuf, PathBuf), String> {
    let java_rel = if cfg!(target_os = "windows") {
        PathBuf::from("jre").join("bin").join("java.exe")
    } else {
        PathBuf::from("jre").join("bin").join("java")
    };
    let jar_rel = PathBuf::from("backend").join("financial-backend.jar");

    let mut roots: Vec<PathBuf> = Vec::new();
    if let Some(dir) = resource_dir {
        roots.push(dir.join("resources"));
        roots.push(dir.to_path_buf());
    }
    roots.push(PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("resources"));

    for root in &roots {
        let java_path = root.join(&java_rel);
        let jar_path = root.join(&jar_rel);
        if java_path.is_file() && jar_path.is_file() {
            return Ok((java_path, jar_path));
        }
    }

    let searched = roots
        .iter()
        .map(|r| r.display().to_string())
        .collect::<Vec<_>>()
        .join(", ");
    Err(format!(
        "Bundled Java runtime or backend JAR was not found. Searched: {searched}"
    ))
}

fn rotate_log_if_oversized(log_path: &Path) {
    if let Ok(meta) = fs::metadata(log_path) {
        if meta.len() > MAX_LOG_SIZE_BYTES {
            let backup = log_path.with_extension("log.1");
            let _ = fs::remove_file(&backup);
            let _ = fs::rename(log_path, backup);
        }
    }
}

pub fn read_sanitized_log_tail(
    log_path: &Path,
    max_lines: usize,
    api_token: &str,
) -> Option<String> {
    let content = fs::read_to_string(log_path).ok()?;
    let lines: Vec<&str> = content.lines().collect();
    if lines.is_empty() {
        return None;
    }
    let start = lines.len().saturating_sub(max_lines);
    let mut joined = lines[start..].join("\n");
    if !api_token.is_empty() {
        joined = joined.replace(api_token, "[REDACTED]");
    }
    Some(joined)
}

fn probe_health_up(port: u16) -> bool {
    let addr: SocketAddr = ([127, 0, 0, 1], port).into();
    let Ok(mut stream) = TcpStream::connect_timeout(&addr, Duration::from_millis(400)) else {
        return false;
    };
    let _ = stream.set_read_timeout(Some(Duration::from_millis(800)));
    let _ = stream.set_write_timeout(Some(Duration::from_millis(800)));

    let req = format!(
        "GET /actuator/health HTTP/1.1\r\nHost: 127.0.0.1:{port}\r\nConnection: close\r\n\r\n"
    );
    if stream.write_all(req.as_bytes()).is_err() {
        return false;
    }

    let mut response = String::new();
    if stream.read_to_string(&mut response).is_err() {
        return false;
    }

    let status_ok = response.starts_with("HTTP/1.1 200") || response.starts_with("HTTP/1.0 200");
    status_ok && response.contains("\"UP\"")
}

fn send_local_shutdown(port: u16, api_token: &str) -> Result<(), String> {
    let addr: SocketAddr = ([127, 0, 0, 1], port).into();
    let mut stream = TcpStream::connect_timeout(&addr, Duration::from_secs(2))
        .map_err(|err| format!("connect shutdown failed: {err}"))?;
    let _ = stream.set_read_timeout(Some(Duration::from_secs(3)));
    let _ = stream.set_write_timeout(Some(Duration::from_secs(2)));

    let req = format!(
        "POST /api/desktop/shutdown HTTP/1.1\r\nHost: 127.0.0.1:{port}\r\nX-Desktop-Token: {api_token}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
    );
    stream
        .write_all(req.as_bytes())
        .map_err(|err| format!("write shutdown failed: {err}"))?;

    let mut buf = [0u8; 256];
    let _ = stream.read(&mut buf);
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp_test_dir(name: &str) -> PathBuf {
        let mut dir = std::env::temp_dir();
        let rand = generate_hex_token(8).expect("random suffix");
        dir.push(format!("financial-desktop-{name}-{rand}"));
        fs::create_dir_all(&dir).expect("create temp test dir");
        dir
    }

    #[test]
    fn allocates_non_zero_loopback_port() {
        let port = allocate_free_local_port().expect("free port");
        assert!(port > 0);
    }

    #[test]
    fn generates_and_persists_installation_secrets() {
        let dir = temp_test_dir("secrets");
        let secrets_path = dir.join("secrets.json");

        let first = load_or_create_secrets(&secrets_path).expect("create secrets");
        let second = load_or_create_secrets(&secrets_path).expect("reload secrets");

        assert_eq!(first.jwt_secret, second.jwt_secret);
        assert_eq!(
            first.whatsapp_encryption_key,
            second.whatsapp_encryption_key
        );
        assert_eq!(BASE64.decode(&first.jwt_secret).unwrap().len(), 32);

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn resolves_admin_bootstrap_env_with_expected_precedence() {
        let dir = temp_test_dir("bootstrap-env");
        let bundled = dir.join("bundled.env");
        let user_cfg = dir.join("user.env");

        fs::write(
            &bundled,
            "\u{feff}APP_ADMIN_BOOTSTRAP_ENABLED=true\nAPP_ADMIN_BOOTSTRAP_EMAIL=bundled@example.com\nAPP_ADMIN_BOOTSTRAP_PASSWORD=BundledPass1!\nIGNORED_KEY=nope\n",
        )
        .expect("write bundled");
        fs::write(
            &user_cfg,
            "APP_ADMIN_BOOTSTRAP_EMAIL=user@example.com\n",
        )
        .expect("write user cfg");

        let process_vars = vec![(
            "APP_ADMIN_BOOTSTRAP_NAME".to_string(),
            "Env Admin".to_string(),
        )];

        let resolved: std::collections::HashMap<String, String> =
            resolve_bootstrap_env_from_sources(&process_vars, &user_cfg, &[bundled])
                .into_iter()
                .collect();

        assert_eq!(
            resolved.get("APP_ADMIN_BOOTSTRAP_ENABLED").map(String::as_str),
            Some("true")
        );
        assert_eq!(
            resolved.get("APP_ADMIN_BOOTSTRAP_NAME").map(String::as_str),
            Some("Env Admin")
        );
        assert_eq!(
            resolved.get("APP_ADMIN_BOOTSTRAP_EMAIL").map(String::as_str),
            Some("user@example.com")
        );
        assert_eq!(
            resolved.get("APP_ADMIN_BOOTSTRAP_PASSWORD").map(String::as_str),
            Some("BundledPass1!")
        );
        assert!(!resolved.contains_key("IGNORED_KEY"));

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn single_instance_lock_blocks_second_holder() {
        let dir = temp_test_dir("lock");
        let lock_path = dir.join("desktop.lock");

        let held = try_acquire_instance_lock(&lock_path).expect("first lock");
        let second = try_acquire_instance_lock(&lock_path);
        assert!(matches!(second, Err(LockAcquireOutcome::AlreadyRunning)));

        drop(held);
        let reacquired = try_acquire_instance_lock(&lock_path);
        assert!(reacquired.is_ok());

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn redacts_api_token_from_log_tail() {
        let dir = temp_test_dir("logs");
        let log_path = dir.join("backend.log");
        fs::write(&log_path, "line1\ntoken=super-secret-token\nline3\n").expect("write log");

        let sanitized =
            read_sanitized_log_tail(&log_path, 10, "super-secret-token").expect("log tail");
        assert!(!sanitized.contains("super-secret-token"));
        assert!(sanitized.contains("[REDACTED]"));

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn swaps_staged_database_and_cleans_wal_files() {
        let dir = temp_test_dir("swap");
        let paths = DesktopPaths::from_base_dir(dir.clone()).expect("desktop paths");
        let wal = PathBuf::from(format!("{}-wal", paths.db_file.display()));
        let shm = PathBuf::from(format!("{}-shm", paths.db_file.display()));
        let staged = paths.backups_dir.join(STAGED_RESTORE_FILENAME);

        fs::write(&paths.db_file, b"old-db-bytes").expect("write old db");
        fs::write(&wal, b"stale-wal").expect("write wal");
        fs::write(&shm, b"stale-shm").expect("write shm");
        fs::write(&staged, b"new-restored-db-bytes").expect("write staged db");

        swap_staged_database(&paths).expect("swap staged database");

        assert_eq!(
            fs::read(&paths.db_file).expect("read swapped db"),
            b"new-restored-db-bytes"
        );
        assert!(!wal.exists());
        assert!(!shm.exists());
        assert!(!staged.exists());

        let _ = fs::remove_dir_all(&dir);
    }
}
