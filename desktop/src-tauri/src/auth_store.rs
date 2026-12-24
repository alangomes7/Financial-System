use keyring::Entry;
use std::sync::Mutex;

const SERVICE_NAME: &str = "br.com.financial.desktop";
const SESSION_ACCOUNT_KEY: &str = "auth_session_v1";

pub trait CredentialVault: Send + Sync {
    fn load(&self) -> Result<Option<String>, String>;
    fn save(&self, payload: &str) -> Result<(), String>;
    fn clear(&self) -> Result<(), String>;
}

pub struct OsKeyringVault {
    service: String,
    account: String,
}

impl Default for OsKeyringVault {
    fn default() -> Self {
        Self {
            service: SERVICE_NAME.to_string(),
            account: SESSION_ACCOUNT_KEY.to_string(),
        }
    }
}

impl OsKeyringVault {
    fn entry(&self) -> Result<Entry, String> {
        Entry::new(&self.service, &self.account)
            .map_err(|err| format!("Unable to access OS credential store: {err}"))
    }
}

impl CredentialVault for OsKeyringVault {
    fn load(&self) -> Result<Option<String>, String> {
        let entry = self.entry()?;
        match entry.get_password() {
            Ok(secret) => {
                if secret.trim().is_empty() {
                    Ok(None)
                } else {
                    Ok(Some(secret))
                }
            }
            Err(keyring::Error::NoEntry) => Ok(None),
            Err(err) => Err(format!("Unable to read session from OS credential store: {err}")),
        }
    }

    fn save(&self, payload: &str) -> Result<(), String> {
        let entry = self.entry()?;
        entry
            .set_password(payload)
            .map_err(|err| format!("Unable to store session in OS credential store: {err}"))
    }

    fn clear(&self) -> Result<(), String> {
        let entry = self.entry()?;
        match entry.delete_credential() {
            Ok(()) | Err(keyring::Error::NoEntry) => Ok(()),
            Err(err) => Err(format!(
                "Unable to clear session from OS credential store: {err}"
            )),
        }
    }
}

pub struct SecureAuthStore {
    vault: Box<dyn CredentialVault>,
    lock: Mutex<()>,
}

impl Default for SecureAuthStore {
    fn default() -> Self {
        Self::new(Box::new(OsKeyringVault::default()))
    }
}

impl SecureAuthStore {
    pub fn new(vault: Box<dyn CredentialVault>) -> Self {
        Self {
            vault,
            lock: Mutex::new(()),
        }
    }

    pub fn load_session(&self) -> Result<Option<String>, String> {
        let _guard = self.lock.lock().expect("auth store mutex poisoned");
        let Some(raw) = self.vault.load()? else {
            return Ok(None);
        };

        // Validate that the stored credential is well-formed JSON with required token fields.
        // Corrupted entries (e.g. after unexpected power loss) are safely discarded.
        match validate_session_json(&raw) {
            Ok(()) => Ok(Some(raw)),
            Err(_) => {
                let _ = self.vault.clear();
                Ok(None)
            }
        }
    }

    pub fn save_session(&self, session_json: Option<String>) -> Result<(), String> {
        let _guard = self.lock.lock().expect("auth store mutex poisoned");
        match session_json {
            Some(raw) if !raw.trim().is_empty() => {
                validate_session_json(&raw)?;
                self.vault.save(&raw)
            }
            _ => self.vault.clear(),
        }
    }

    pub fn clear_session(&self) -> Result<(), String> {
        let _guard = self.lock.lock().expect("auth store mutex poisoned");
        self.vault.clear()
    }
}

pub fn validate_session_json(raw: &str) -> Result<(), String> {
    let parsed: serde_json::Value = serde_json::from_str(raw)
        .map_err(|_| "Invalid session payload format.".to_string())?;
    let obj = parsed
        .as_object()
        .ok_or_else(|| "Session payload must be a JSON object.".to_string())?;

    for field in ["accessToken", "refreshToken", "accountType"] {
        let valid = obj
            .get(field)
            .and_then(|v| v.as_str())
            .map(|s| !s.trim().is_empty())
            .unwrap_or(false);
        if !valid {
            return Err(format!("Session payload missing required field '{field}'."));
        }
    }

    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Arc;

    #[derive(Default)]
    struct MemoryVault {
        value: Mutex<Option<String>>,
    }

    impl CredentialVault for Arc<MemoryVault> {
        fn load(&self) -> Result<Option<String>, String> {
            Ok(self.value.lock().unwrap().clone())
        }

        fn save(&self, payload: &str) -> Result<(), String> {
            *self.value.lock().unwrap() = Some(payload.to_string());
            Ok(())
        }

        fn clear(&self) -> Result<(), String> {
            *self.value.lock().unwrap() = None;
            Ok(())
        }
    }

    #[test]
    fn saves_loads_and_clears_valid_session_json() {
        let mem = Arc::new(MemoryVault::default());
        let store = SecureAuthStore::new(Box::new(Arc::clone(&mem)));

        assert_eq!(store.load_session().unwrap(), None);

        let payload = r#"{"accessToken":"acc-123","refreshToken":"ref-456","accountType":"COMPANY_ACCOUNT","accountId":"u1","companyId":"c1","email":"user@test.local"}"#;
        store.save_session(Some(payload.to_string())).unwrap();
        assert_eq!(store.load_session().unwrap().as_deref(), Some(payload));

        store.clear_session().unwrap();
        assert_eq!(store.load_session().unwrap(), None);
    }

    #[test]
    fn rejects_malformed_session_and_recovers_from_corrupted_vault_data() {
        let mem = Arc::new(MemoryVault::default());
        let store = SecureAuthStore::new(Box::new(Arc::clone(&mem)));

        assert!(store.save_session(Some("not-json".to_string())).is_err());
        assert!(store
            .save_session(Some(r#"{"accessToken":"only-access"}"#.to_string()))
            .is_err());

        // Simulate corrupted state left in vault
        *mem.value.lock().unwrap() = Some("{corrupted-json".to_string());
        assert_eq!(store.load_session().unwrap(), None);
        assert_eq!(*mem.value.lock().unwrap(), None);
    }
}
