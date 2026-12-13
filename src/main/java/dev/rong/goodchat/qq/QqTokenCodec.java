package dev.rong.goodchat.qq;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/** Two AES-GCM layers bind an API mapping to a OneBot-verified group and this server. */
final class QqTokenCodec {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final File secretFile;
    private volatile byte[] cachedServerKey;

    QqTokenCodec(File dataFolder) {
        this.secretFile = new File(dataFolder, "qq-bridge-secret.bin");
    }

    String seal(String connectionKey, String mapping) throws Exception {
        byte[] salt = random(16);
        byte[] innerNonce = random(12);
        byte[] outerNonce = random(12);
        byte[] inner = encrypt(derive(connectionKey, salt), innerNonce, mapping.getBytes(StandardCharsets.UTF_8));
        byte[] outer = encrypt(serverKey(), outerNonce, inner);
        ByteBuffer data = ByteBuffer.allocate(1 + salt.length + innerNonce.length + outerNonce.length + outer.length);
        data.put((byte) 1).put(salt).put(innerNonce).put(outerNonce).put(outer);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data.array());
    }

    boolean matches(String connectionKey, String token, String mapping) {
        if (connectionKey == null || token == null || token.isBlank() || mapping == null) return false;
        try {
            byte[] raw = Base64.getUrlDecoder().decode(token);
            if (raw.length < 80 || raw.length > 8192) return false;
            ByteBuffer data = ByteBuffer.wrap(raw);
            if (data.get() != 1) return false;
            byte[] salt = new byte[16], innerNonce = new byte[12], outerNonce = new byte[12];
            data.get(salt).get(innerNonce).get(outerNonce);
            byte[] outer = new byte[data.remaining()];
            data.get(outer);
            byte[] inner = decrypt(serverKey(), outerNonce, outer);
            byte[] plain = decrypt(derive(connectionKey, salt), innerNonce, inner);
            return MessageDigest.isEqual(plain, mapping.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            return false;
        }
    }

    private byte[] serverKey() throws Exception {
        byte[] cached = cachedServerKey;
        if (cached != null) return cached;
        synchronized (this) {
            if (cachedServerKey != null) return cachedServerKey;
            if (!secretFile.exists()) {
                if (secretFile.toPath().getParent() != null) {
                    Files.createDirectories(secretFile.toPath().getParent());
                }
                byte[] key = random(32);
                try {
                    Files.write(secretFile.toPath(), key, java.nio.file.StandardOpenOption.CREATE_NEW);
                } catch (java.nio.file.FileAlreadyExistsException ignored) {
                }
            }
            byte[] key = Files.readAllBytes(secretFile.toPath());
            if (key.length != 32) throw new IllegalStateException("QQ server secret 长度错误");
            cachedServerKey = key;
            return key;
        }
    }

    private static byte[] derive(String key, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(key.toCharArray(), salt, 120_000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] encrypt(byte[] key, byte[] nonce, byte[] plain) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        return cipher.doFinal(plain);
    }

    private static byte[] decrypt(byte[] key, byte[] nonce, byte[] encrypted) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        return cipher.doFinal(encrypted);
    }

    private static byte[] random(int size) {
        byte[] data = new byte[size];
        RANDOM.nextBytes(data);
        return data;
    }
}
