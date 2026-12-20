package tw.nekomimi.nekogram.llm.custom;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.nio.ByteBuffer;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Storage for the independent Telegram Custom AI feature.
 * It deliberately does not read or write the AI Translator configuration.
 */
public final class CustomAIConfig {
    private static final String PREFS = "telegram_custom_ai";
    private static final String KEY_ALIAS = "telegram_custom_ai_api_key_v1";
    private static final String KEY_PROVIDER = "provider";
    private static final String KEY_BASE_URL = "base_url";
    private static final String KEY_MODEL = "model";
    private static final String KEY_SYSTEM_PROMPT = "system_prompt";
    private static final String KEY_API_KEY = "api_key_encrypted";

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private CustomAIConfig() {}

    public static String getProvider() {
        return prefs().getString(KEY_PROVIDER, "openai-compatible");
    }

    public static void setProvider(String value) {
        prefs().edit().putString(KEY_PROVIDER, value == null ? "openai-compatible" : value).apply();
    }

    public static String getBaseUrl() {
        return prefs().getString(KEY_BASE_URL, "https://api.openai.com/v1");
    }

    public static void setBaseUrl(String value) {
        prefs().edit().putString(KEY_BASE_URL, value == null ? "" : value.trim()).apply();
    }

    public static String getModel() {
        return prefs().getString(KEY_MODEL, "");
    }

    public static void setModel(String value) {
        prefs().edit().putString(KEY_MODEL, value == null ? "" : value.trim()).apply();
    }

    public static String getSystemPrompt() {
        return prefs().getString(KEY_SYSTEM_PROMPT, "You are a helpful assistant. Follow the user's instruction and return only the rewritten message.");
    }

    public static void setSystemPrompt(String value) {
        prefs().edit().putString(KEY_SYSTEM_PROMPT, value == null ? "" : value).apply();
    }

    public static boolean hasApiKey() {
        return !prefs().getString(KEY_API_KEY, "").isEmpty() && !getApiKey().isEmpty();
    }

    public static void setApiKey(String value) {
        try {
            String key = value == null ? "" : value.trim();
            if (key.isEmpty()) {
                prefs().edit().remove(KEY_API_KEY).apply();
                return;
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey());
            byte[] encrypted = cipher.doFinal(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] iv = cipher.getIV();
            ByteBuffer buffer = ByteBuffer.allocate(1 + iv.length + encrypted.length);
            buffer.put((byte) iv.length).put(iv).put(encrypted);
            prefs().edit().putString(KEY_API_KEY, Base64.encodeToString(buffer.array(), Base64.NO_WRAP)).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static String getApiKey() {
        String stored = prefs().getString(KEY_API_KEY, "");
        if (stored.isEmpty()) return "";
        try {
            byte[] data = Base64.decode(stored, Base64.NO_WRAP);
            ByteBuffer buffer = ByteBuffer.wrap(data);
            int ivLength = buffer.get() & 0xff;
            if (ivLength <= 0 || ivLength > 32 || buffer.remaining() <= ivLength) return "";
            byte[] iv = new byte[ivLength];
            buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encrypted), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            FileLog.e(e);
            return "";
        }
    }

    public static boolean isConfigured() {
        return !getApiKey().isEmpty() && !getBaseUrl().trim().isEmpty() && !getModel().trim().isEmpty();
    }

    private static SecretKey getSecretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return ((KeyStore.SecretKeyEntry) keyStore.getEntry(KEY_ALIAS, null)).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
