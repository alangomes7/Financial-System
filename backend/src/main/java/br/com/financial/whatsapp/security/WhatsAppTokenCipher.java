package br.com.financial.whatsapp.security;

import br.com.financial.whatsapp.config.WhatsAppProperties;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class WhatsAppTokenCipher {

  private static final int NONCE_LENGTH_BYTES = 12;
  private static final int TAG_LENGTH_BITS = 128;

  private final WhatsAppProperties properties;
  private final SecureRandom random = new SecureRandom();

  public WhatsAppTokenCipher(WhatsAppProperties properties) {
    this.properties = properties;
  }

  private SecretKeySpec key() {
    String rawKey = properties.getTokenEncryptionKey();
    if (rawKey == null || rawKey.isBlank()) {
      throw new IllegalStateException("APP_WHATSAPP_TOKEN_ENCRYPTION_KEY is not configured");
    }
    try {
      byte[] decoded = Base64.getDecoder().decode(rawKey.trim());
      if (decoded.length != 32) {
        throw new IllegalStateException(
            "APP_WHATSAPP_TOKEN_ENCRYPTION_KEY must be base64 for 32 bytes");
      }
      return new SecretKeySpec(decoded, "AES");
    } catch (IllegalArgumentException ex) {
      throw new IllegalStateException("APP_WHATSAPP_TOKEN_ENCRYPTION_KEY must be valid base64", ex);
    }
  }

  public String encrypt(String plaintext) {
    if (plaintext == null || plaintext.isBlank()) {
      throw new IllegalArgumentException("Token plaintext must not be blank");
    }
    try {
      byte[] nonce = new byte[NONCE_LENGTH_BYTES];
      random.nextBytes(nonce);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
      byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
      byte[] combined =
          ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array();
      return Base64.getEncoder().encodeToString(combined);
    } catch (IllegalStateException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new IllegalStateException("Token encryption failed", ex);
    }
  }

  public String decrypt(String ciphertextBase64) {
    if (ciphertextBase64 == null || ciphertextBase64.isBlank()) {
      throw new IllegalStateException("Encrypted token is missing");
    }
    try {
      byte[] bytes = Base64.getDecoder().decode(ciphertextBase64);
      if (bytes.length <= NONCE_LENGTH_BYTES) {
        throw new IllegalStateException("Encrypted token payload is invalid");
      }
      ByteBuffer buffer = ByteBuffer.wrap(bytes);
      byte[] nonce = new byte[NONCE_LENGTH_BYTES];
      buffer.get(nonce);
      byte[] ciphertext = new byte[buffer.remaining()];
      buffer.get(ciphertext);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
      return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    } catch (IllegalStateException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new IllegalStateException("Token decryption failed", ex);
    }
  }
}
