package com.example.mobileapps;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class PasswordRepository {

    private static final String KEY_ENTRIES = "entries_json";
    private static final String KEY_CATEGORIES = "categories_json";

    private final SharedPreferences preferences;
    private final PasswordCipher passwordCipher;

    public PasswordRepository(SharedPreferences preferences, PasswordCipher passwordCipher) {
        this.preferences = preferences;
        this.passwordCipher = passwordCipher;
    }

    public List<PasswordEntry> getEntries() {
        List<PasswordEntry> entries = new ArrayList<>();
        String rawJson = preferences.getString(KEY_ENTRIES, "[]");

        try {
            JSONArray jsonArray = new JSONArray(rawJson);
            for (int index = 0; index < jsonArray.length(); index++) {
                JSONObject jsonObject = jsonArray.getJSONObject(index);
                entries.add(PasswordEntry.fromJson(jsonObject));
            }
        } catch (Exception exception) {
            return new ArrayList<>();
        }

        entries.sort(Comparator.comparing(PasswordEntry::getTitle, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    public List<String> getCategories() {
        Set<String> categories = new LinkedHashSet<>();
        String rawJson = preferences.getString(KEY_CATEGORIES, "[]");

        try {
            JSONArray jsonArray = new JSONArray(rawJson);
            for (int index = 0; index < jsonArray.length(); index++) {
                String category = normalizeCategory(jsonArray.optString(index));
                if (!category.isEmpty()) {
                    categories.add(category);
                }
            }
        } catch (Exception ignored) {
            // Fall back to categories from entries.
        }

        for (PasswordEntry entry : getEntries()) {
            categories.add(normalizeCategory(entry.getCategory()));
        }

        categories.remove("");
        if (categories.isEmpty()) {
            categories.add("General");
        }

        return new ArrayList<>(categories);
    }

    public boolean isEmpty() {
        return getEntries().isEmpty();
    }

    public boolean addCategory(String category) {
        String normalizedCategory = normalizeCategory(category);
        if (normalizedCategory.isEmpty()) {
            return false;
        }

        List<String> categories = getCategories();
        for (String existingCategory : categories) {
            if (existingCategory.equalsIgnoreCase(normalizedCategory)) {
                return false;
            }
        }

        categories.add(normalizedCategory);
        saveCategories(categories);
        return true;
    }

    public boolean renameCategory(String oldCategory, String newCategory) {
        String normalizedOldCategory = normalizeCategory(oldCategory);
        String normalizedNewCategory = normalizeCategory(newCategory);
        if (normalizedOldCategory.isEmpty() || normalizedNewCategory.isEmpty()) {
            return false;
        }

        List<String> categories = getCategories();
        boolean found = false;
        for (String existingCategory : categories) {
            if (existingCategory.equalsIgnoreCase(normalizedNewCategory)
                    && !existingCategory.equalsIgnoreCase(normalizedOldCategory)) {
                return false;
            }
            if (existingCategory.equalsIgnoreCase(normalizedOldCategory)) {
                found = true;
            }
        }

        if (!found) {
            return false;
        }

        List<String> updatedCategories = new ArrayList<>();
        for (String category : categories) {
            if (category.equalsIgnoreCase(normalizedOldCategory)) {
                updatedCategories.add(normalizedNewCategory);
            } else {
                updatedCategories.add(category);
            }
        }

        List<PasswordEntry> updatedEntries = new ArrayList<>();
        for (PasswordEntry entry : getEntries()) {
            if (entry.getCategory().equalsIgnoreCase(normalizedOldCategory)) {
                updatedEntries.add(new PasswordEntry(
                        entry.getId(),
                        entry.getTitle(),
                        normalizedNewCategory,
                        entry.getUsername(),
                        entry.getEncryptedPassword(),
                        entry.getRecoveryQuestion(),
                        entry.getRecoveryAnswer()
                ));
            } else {
                updatedEntries.add(entry);
            }
        }

        saveCategories(updatedCategories);
        saveEntries(updatedEntries);
        return true;
    }

    public boolean deleteCategory(String category) {
        String normalizedCategory = normalizeCategory(category);
        if (normalizedCategory.isEmpty()) {
            return false;
        }

        for (PasswordEntry entry : getEntries()) {
            if (entry.getCategory().equalsIgnoreCase(normalizedCategory)) {
                return false;
            }
        }

        List<String> updatedCategories = new ArrayList<>();
        boolean removed = false;
        for (String existingCategory : getCategories()) {
            if (existingCategory.equalsIgnoreCase(normalizedCategory)) {
                removed = true;
            } else {
                updatedCategories.add(existingCategory);
            }
        }

        if (!removed) {
            return false;
        }

        saveCategories(updatedCategories);
        return true;
    }

    public void upsert(PasswordEntry entry) {
        List<PasswordEntry> entries = getEntries();
        boolean updated = false;
        for (int index = 0; index < entries.size(); index++) {
            if (entries.get(index).getId().equals(entry.getId())) {
                entries.set(index, entry);
                updated = true;
                break;
            }
        }

        if (!updated) {
            entries.add(entry);
        }

        ensureCategoryExists(entry.getCategory());
        saveEntries(entries);
    }

    public void delete(String id) {
        List<PasswordEntry> entries = getEntries();
        entries.removeIf(entry -> entry.getId().equals(id));
        saveEntries(entries);
    }

    public void seedDefaults() throws Exception {
        List<String> defaultCategories = new ArrayList<>();
        defaultCategories.add("Social");
        defaultCategories.add("Email");
        defaultCategories.add("Finance");
        defaultCategories.add("Shopping");
        defaultCategories.add("General");
        saveCategories(defaultCategories);

        List<PasswordEntry> defaults = new ArrayList<>();
        defaults.add(buildSampleEntry("Facebook", "Social", "natalie.ong", "Fb!Vault2026", "What is your first pet's name?", "Milo"));
        defaults.add(buildSampleEntry("Gmail", "Email", "natalie.school", "Gm!lInbox88", "", ""));
        defaults.add(buildSampleEntry("Instagram", "Social", "nat.creates", "Insta#Flow77", "What city were you born in?", "Ipoh"));
        defaults.add(buildSampleEntry("Maybank", "Finance", "nataliebank", "SafeBank@321", "", ""));
        defaults.add(buildSampleEntry("Shopee", "Shopping", "natshopper", "ShopEasy!55", "What is your favorite snack?", "Chips"));
        saveEntries(defaults);
    }

    public void clearAll() {
        preferences.edit()
                .remove(KEY_ENTRIES)
                .remove(KEY_CATEGORIES)
                .apply();
    }

    private PasswordEntry buildSampleEntry(
            String title,
            String category,
            String username,
            String password,
            String recoveryQuestion,
            String recoveryAnswer
    ) throws Exception {
        return new PasswordEntry(
                UUID.randomUUID().toString(),
                title,
                category,
                username,
                passwordCipher.encrypt(password),
                recoveryQuestion,
                recoveryAnswer
        );
    }

    private void ensureCategoryExists(String category) {
        addCategory(category);
    }

    private void saveEntries(List<PasswordEntry> entries) {
        JSONArray jsonArray = new JSONArray();
        for (PasswordEntry entry : entries) {
            try {
                jsonArray.put(entry.toJson());
            } catch (Exception ignored) {
                // Skip malformed entries instead of blocking the whole save.
            }
        }
        preferences.edit().putString(KEY_ENTRIES, jsonArray.toString()).apply();
    }

    private void saveCategories(List<String> categories) {
        JSONArray jsonArray = new JSONArray();
        for (String category : categories) {
            String normalizedCategory = normalizeCategory(category);
            if (!normalizedCategory.isEmpty()) {
                jsonArray.put(normalizedCategory);
            }
        }
        preferences.edit().putString(KEY_CATEGORIES, jsonArray.toString()).apply();
    }

    private String normalizeCategory(String category) {
        return category == null ? "" : category.trim();
    }
}
