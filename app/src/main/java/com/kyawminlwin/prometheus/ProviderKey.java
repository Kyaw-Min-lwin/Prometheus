package com.kyawminlwin.prometheus;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class ProviderKey {
    static String parsePasted(String text) {
        String value = text.trim();
        if (!value.matches("(?:AQ\\.)?[A-Za-z0-9_-]{20,256}")) {
            throw new IllegalArgumentException("Invalid API key format");
        }
        return value;
    }

    private final SharedPreferences preferences;
    private final String alias;

    ProviderKey(Context context, ReviewEngine engine) {
        boolean gemini = engine == ReviewEngine.GEMINI;
        alias = gemini ? "prometheus-gemini" : "prometheus-openai";
        preferences = context.getSharedPreferences(
                gemini ? "verification_credentials" : "verification_credentials_openai", Context.MODE_PRIVATE);
    }

    boolean configured() {
        return preferences.contains("ciphertext");
    }

    void save(String value) throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] ciphertext = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        if (!preferences.edit().putString("iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                .putString("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP)).commit()) {
            throw new IOException("Key storage failed");
        }
    }

    String read() throws GeneralSecurityException, IOException {
        String iv = preferences.getString("iv", null);
        String ciphertext = preferences.getString("ciphertext", null);
        if (iv == null || ciphertext == null) {
            throw new GeneralSecurityException("Key not configured");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    void clear() {
        preferences.edit().clear().apply();
    }

    private SecretKey key(boolean create) throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(alias, null);
        if (existing != null) {
            return existing;
        }
        if (!create) {
            throw new GeneralSecurityException("Key unavailable");
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
}
