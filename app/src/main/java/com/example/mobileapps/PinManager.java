package com.example.mobileapps;

import android.content.SharedPreferences;
import android.util.Base64;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.KeySpec;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class PinManager {

    private static final String KEY_PIN_HASH = "pin_hash";
    private static final String KEY_PIN_SALT = "pin_salt";
    private static final String KEY_RECOVERY_QUESTION = "recovery_question";
    private static final String KEY_RECOVERY_ANSWER_HASH = "recovery_answer_hash";
    private static final String KEY_RECOVERY_ANSWER_SALT = "recovery_answer_salt";
    private static final int SALT_LENGTH = 16;
    private static final int HASH_LENGTH = 256;
    private static final int ITERATIONS = 120000;

    private final SharedPreferences preferences;

    public PinManager(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    public boolean hasPin() {
        return preferences.contains(KEY_PIN_HASH) && preferences.contains(KEY_PIN_SALT);
    }

    public boolean hasRecoverySetup() {
        return preferences.contains(KEY_RECOVERY_QUESTION)
                && preferences.contains(KEY_RECOVERY_ANSWER_HASH)
                && preferences.contains(KEY_RECOVERY_ANSWER_SALT);
    }

    public void savePin(String pin) throws Exception {
        saveHashedValue(pin, KEY_PIN_HASH, KEY_PIN_SALT);
    }

    public void saveRecoveryQuestion(String question, String answer) throws Exception {
        preferences.edit().putString(KEY_RECOVERY_QUESTION, question.trim()).apply();
        saveHashedValue(answer.trim(), KEY_RECOVERY_ANSWER_HASH, KEY_RECOVERY_ANSWER_SALT);
    }

    public void setupPinAndRecovery(String pin, String question, String answer) throws Exception {
        savePin(pin);
        saveRecoveryQuestion(question, answer);
    }

    public boolean verifyPin(String pin) {
        return verifyValue(pin, KEY_PIN_HASH, KEY_PIN_SALT);
    }

    public boolean verifyRecoveryAnswer(String answer) {
        return verifyValue(answer.trim(), KEY_RECOVERY_ANSWER_HASH, KEY_RECOVERY_ANSWER_SALT);
    }

    public String getRecoveryQuestion() {
        return preferences.getString(KEY_RECOVERY_QUESTION, "");
    }

    public void resetPin(String newPin) throws Exception {
        savePin(newPin);
    }

    public void clearAll() {
        preferences.edit()
                .remove(KEY_PIN_HASH)
                .remove(KEY_PIN_SALT)
                .remove(KEY_RECOVERY_QUESTION)
                .remove(KEY_RECOVERY_ANSWER_HASH)
                .remove(KEY_RECOVERY_ANSWER_SALT)
                .apply();
    }

    private void saveHashedValue(String value, String hashKey, String saltKey) throws Exception {
        byte[] salt = new byte[SALT_LENGTH];
        new SecureRandom().nextBytes(salt);
        byte[] hash = hashValue(value, salt);
        preferences.edit()
                .putString(saltKey, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(hashKey, Base64.encodeToString(hash, Base64.NO_WRAP))
                .apply();
    }

    private boolean verifyValue(String value, String hashKey, String saltKey) {
        try {
            byte[] salt = Base64.decode(preferences.getString(saltKey, ""), Base64.NO_WRAP);
            byte[] expectedHash = Base64.decode(preferences.getString(hashKey, ""), Base64.NO_WRAP);
            byte[] actualHash = hashValue(value, salt);
            return MessageDigest.isEqual(expectedHash, actualHash);
        } catch (Exception exception) {
            return false;
        }
    }

    private byte[] hashValue(String value, byte[] salt) throws Exception {
        KeySpec keySpec = new PBEKeySpec(value.toCharArray(), salt, ITERATIONS, HASH_LENGTH);
        SecretKeyFactory secretKeyFactory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        return secretKeyFactory.generateSecret(keySpec).getEncoded();
    }
}
