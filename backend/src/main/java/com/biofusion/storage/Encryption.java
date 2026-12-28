package com.biofusion.storage;

import java.security.*;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class Encryption {
    public record Sealed(byte[] ciphertext, byte[] nonce) {}

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public Encryption(@Value("${biofusion.data-key}") String base64) {
        byte[] raw = Base64.getDecoder().decode(base64);
        if (raw.length != 32) throw new IllegalStateException("Data key must be 32 bytes");
        key = new SecretKeySpec(raw, "AES");
    }

    public Sealed encrypt(byte[] plain, String context) {
        try {
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(context.getBytes());   // ties the data to its record
            return new Sealed(cipher.doFinal(plain), nonce);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public byte[] decrypt(byte[] ciphertext, byte[] nonce, String context) {
        try {
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(context.getBytes());
            return cipher.doFinal(ciphertext);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot decrypt biometric data", e);
        }
    }
}