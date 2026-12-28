package com.buddyapps.autoreply.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * AES-256-GCM encryption backed by Android Keystore. Only the encrypted blob is
 * stored in SharedPreferences; the raw secret never touches disk, logs or backups.
 */
public final class SecureStore {
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "autoreply_master_v1";
    private static final String PREFIX = "sec_";
    private final SharedPreferences sp;

    public SecureStore(Context context) {
        this.sp = context.getApplicationContext().getSharedPreferences("autoreply_secure", Context.MODE_PRIVATE);
        try {
            ensureKey();
        } catch (Throwable ignored) {
        }
    }

    private static synchronized void ensureKey() throws Exception {
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return;
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build();
        kg.init(spec);
        kg.generateKey();
    }

    private static SecretKey key() throws Exception {
        ensureKey();
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        return (SecretKey) ks.getKey(ALIAS, null);
    }

    public synchronized boolean put(String id, String plain) {
        if (plain == null || plain.isEmpty()) {
            remove(id);
            return true;
        }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(plain.getBytes("UTF-8"));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(iv);
            out.write(ct);
            sp.edit().putString(PREFIX + id, Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)).apply();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public synchronized String get(String id) {
        String blob = sp.getString(PREFIX + id, "");
        if (blob == null || blob.isEmpty()) return "";
        try {
            byte[] all = Base64.decode(blob, Base64.NO_WRAP);
            if (all.length < 14) return "";
            byte[] iv = new byte[12];
            System.arraycopy(all, 0, iv, 0, 12);
            byte[] ct = new byte[all.length - 12];
            System.arraycopy(all, 12, ct, 0, ct.length);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            return new String(c.doFinal(ct), "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    public synchronized boolean has(String id) {
        String v = get(id);
        return v != null && !v.isEmpty();
    }

    public synchronized void remove(String id) {
        sp.edit().remove(PREFIX + id).apply();
    }

    public String hint(String id) {
        String v = get(id);
        if (v == null || v.isEmpty()) return "";
        if (v.length() <= 4) return "••••";
        return "••••" + v.substring(v.length() - 4);
    }
}
