package br.com.financial.desktop;

import br.com.financial.common.exception.BadRequestException;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM encryption utility for portable backup archives using PBKDF2WithHmacSHA256 key
 * derivation. Payload layout: {@code [16-byte salt][12-byte IV][ciphertext + 16-byte GCM tag]}.
 */
public final class BackupCrypto {

  private static final String KDF_ALGORITHM = "PBKDF2WithHmacSHA256";
  private static final String CIPHER_ALGORITHM = "AES/GCM/NoPadding";
  private static final int ITERATIONS = 65_536;
  private static final int KEY_LENGTH_BITS = 256;
  private static final int SALT_LENGTH_BYTES = 16;
  private static final int IV_LENGTH_BYTES = 12;
  private static final int TAG_LENGTH_BITS = 128;
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private BackupCrypto() {}

  public static byte[] encrypt(byte[] plaintext, char[] password) {
    if (password == null || password.length == 0) {
      throw new BadRequestException("Backup encryption password must not be empty");
    }
    byte[] salt = new byte[SALT_LENGTH_BYTES];
    byte[] iv = new byte[IV_LENGTH_BYTES];
    SECURE_RANDOM.nextBytes(salt);
    SECURE_RANDOM.nextBytes(iv);

    try {
      SecretKeySpec key = deriveKey(password, salt);
      Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
      byte[] ciphertext = cipher.doFinal(plaintext);

      return ByteBuffer.allocate(salt.length + iv.length + ciphertext.length)
          .put(salt)
          .put(iv)
          .put(ciphertext)
          .array();
    } catch (Exception ex) {
      throw new IllegalStateException("Failed to encrypt backup payload", ex);
    }
  }

  public static byte[] decrypt(byte[] payload, char[] password) {
    if (password == null || password.length == 0) {
      throw new BadRequestException("Backup encryption password is required");
    }
    if (payload == null || payload.length <= SALT_LENGTH_BYTES + IV_LENGTH_BYTES + 16) {
      throw new BadRequestException("Invalid backup encryption password or corrupted archive");
    }

    try {
      ByteBuffer buffer = ByteBuffer.wrap(payload);
      byte[] salt = new byte[SALT_LENGTH_BYTES];
      byte[] iv = new byte[IV_LENGTH_BYTES];
      buffer.get(salt);
      buffer.get(iv);
      byte[] ciphertext = new byte[buffer.remaining()];
      buffer.get(ciphertext);

      SecretKeySpec key = deriveKey(password, salt);
      Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
      return cipher.doFinal(ciphertext);
    } catch (Exception ex) {
      throw new BadRequestException("Invalid backup encryption password or corrupted archive");
    }
  }

  private static SecretKeySpec deriveKey(char[] password, byte[] salt) throws Exception {
    PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_LENGTH_BITS);
    try {
      byte[] keyBytes = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).getEncoded();
      try {
        return new SecretKeySpec(keyBytes, "AES");
      } finally {
        Arrays.fill(keyBytes, (byte) 0);
      }
    } finally {
      spec.clearPassword();
    }
  }
}
