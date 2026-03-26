package com.example.mobileapps;

import org.json.JSONException;
import org.json.JSONObject;

public class PasswordEntry {

    private static final String KEY_ID = "id";
    private static final String KEY_TITLE = "title";
    private static final String LEGACY_KEY_TITLE = "siteName";
    private static final String KEY_CATEGORY = "category";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_ENCRYPTED_PASSWORD = "encryptedPassword";
    private static final String KEY_RECOVERY_QUESTION = "recoveryQuestion";
    private static final String KEY_RECOVERY_ANSWER = "recoveryAnswer";

    private final String id;
    private final String title;
    private final String category;
    private final String username;
    private final String encryptedPassword;
    private final String recoveryQuestion;
    private final String recoveryAnswer;

    public PasswordEntry(
            String id,
            String title,
            String category,
            String username,
            String encryptedPassword,
            String recoveryQuestion,
            String recoveryAnswer
    ) {
        this.id = id;
        this.title = title;
        this.category = category == null || category.trim().isEmpty() ? "General" : category.trim();
        this.username = username;
        this.encryptedPassword = encryptedPassword;
        this.recoveryQuestion = recoveryQuestion == null ? "" : recoveryQuestion.trim();
        this.recoveryAnswer = recoveryAnswer == null ? "" : recoveryAnswer.trim();
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getCategory() {
        return category;
    }

    public String getUsername() {
        return username;
    }

    public String getEncryptedPassword() {
        return encryptedPassword;
    }

    public String getRecoveryQuestion() {
        return recoveryQuestion;
    }

    public String getRecoveryAnswer() {
        return recoveryAnswer;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject jsonObject = new JSONObject();
        jsonObject.put(KEY_ID, id);
        jsonObject.put(KEY_TITLE, title);
        jsonObject.put(KEY_CATEGORY, category);
        jsonObject.put(KEY_USERNAME, username);
        jsonObject.put(KEY_ENCRYPTED_PASSWORD, encryptedPassword);
        jsonObject.put(KEY_RECOVERY_QUESTION, recoveryQuestion);
        jsonObject.put(KEY_RECOVERY_ANSWER, recoveryAnswer);
        return jsonObject;
    }

    public static PasswordEntry fromJson(JSONObject jsonObject) throws JSONException {
        String title = jsonObject.has(KEY_TITLE)
                ? jsonObject.getString(KEY_TITLE)
                : jsonObject.optString(LEGACY_KEY_TITLE, "Untitled");

        return new PasswordEntry(
                jsonObject.getString(KEY_ID),
                title,
                jsonObject.optString(KEY_CATEGORY, "General"),
                jsonObject.getString(KEY_USERNAME),
                jsonObject.getString(KEY_ENCRYPTED_PASSWORD),
                jsonObject.optString(KEY_RECOVERY_QUESTION, ""),
                jsonObject.optString(KEY_RECOVERY_ANSWER, "")
        );
    }
}
