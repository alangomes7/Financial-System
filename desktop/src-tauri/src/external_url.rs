pub fn validate_external_url(raw: &str) -> Result<String, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err("External URL cannot be empty.".to_string());
    }

    if trimmed
        .chars()
        .any(|ch| ch.is_control() || ch.is_whitespace())
    {
        return Err("External URL contains invalid whitespace or control characters.".to_string());
    }

    let Some(rest) = trimmed.strip_prefix("https://") else {
        return Err("Only https:// external URLs are permitted.".to_string());
    };

    let authority_end = rest.find(['/', '?', '#']).unwrap_or(rest.len());
    let authority = &rest[..authority_end];
    if authority.is_empty() {
        return Err("External URL is missing a host.".to_string());
    }

    if authority.contains('@') {
        return Err("External URL must not include userinfo.".to_string());
    }

    let (host, port_opt) = match authority.rsplit_once(':') {
        Some((h, p)) => (h, Some(p)),
        None => (authority, None),
    };

    if let Some(port) = port_opt {
        if port.is_empty() || !port.chars().all(|c| c.is_ascii_digit()) {
            return Err("External URL contains an invalid port.".to_string());
        }
    }

    if host.is_empty()
        || !host.contains('.')
        || host.starts_with('.')
        || host.ends_with('.')
        || host.contains("..")
        || !host
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || c == '.' || c == '-')
    {
        return Err("External URL contains an invalid host.".to_string());
    }

    Ok(trimmed.to_string())
}

pub fn redact_url_for_log(raw: &str) -> String {
    let trimmed = raw.trim();
    let Some(rest) = trimmed.strip_prefix("https://") else {
        return "<invalid-url>".to_string();
    };
    let authority_end = rest.find(['/', '?', '#']).unwrap_or(rest.len());
    let authority = &rest[..authority_end];
    if authority.is_empty()
        || authority.contains('@')
        || authority.chars().any(|c| c.is_control() || c.is_whitespace())
    {
        return "<invalid-url>".to_string();
    }
    let host = authority
        .rsplit_once(':')
        .map(|(h, _)| h)
        .unwrap_or(authority);
    if host.is_empty()
        || !host.contains('.')
        || host.starts_with('.')
        || host.ends_with('.')
        || !host
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || c == '.' || c == '-')
    {
        return "<invalid-url>".to_string();
    }
    format!("https://{host}/<redacted>")
}

#[cfg(test)]
mod tests {
    use super::{redact_url_for_log, validate_external_url};

    #[test]
    fn accepts_valid_whatsapp_https_url() {
        let url = "https://wa.me/5511999990001?text=Ol%C3%A1%20Mundo";
        assert_eq!(validate_external_url(url).as_deref(), Ok(url));
    }

    #[test]
    fn rejects_invalid_schemes_and_malformed_urls() {
        let cases = [
            "",
            "   ",
            "http://wa.me/5511999990001",
            "file:///etc/passwd",
            "javascript:alert(1)",
            "data:text/html,<script>alert(1)</script>",
            "whatsapp://send?phone=5511999990001",
            "https://wa.me/5511999990001?text=hello world",
            "https://wa.me/5511999990001\nhttps://evil.example",
            "https:///no-host",
            "https://user:pass@wa.me/5511999990001",
            "https://localhost/test",
            "https://wa.me:abc/5511999990001",
            "https://.wa.me/5511999990001",
        ];

        for case in cases {
            assert!(
                validate_external_url(case).is_err(),
                "expected rejection for: {case:?}"
            );
        }
    }

    #[test]
    fn redact_url_for_log_strips_phone_and_query() {
        assert_eq!(
            redact_url_for_log("https://wa.me/5511999990001?text=Secret%20Message"),
            "https://wa.me/<redacted>"
        );
        assert_eq!(
            redact_url_for_log("https://wa.me:443/5511999990001"),
            "https://wa.me/<redacted>"
        );
        assert_eq!(redact_url_for_log("http://wa.me/5511999990001"), "<invalid-url>");
        assert_eq!(redact_url_for_log("not a url"), "<invalid-url>");
    }
}
