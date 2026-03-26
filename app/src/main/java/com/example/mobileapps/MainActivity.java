package com.example.mobileapps;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "password_manager_prefs";
    private static final String STATE_UNLOCKED = "state_unlocked";

    private LinearLayout authContainer;
    private LinearLayout vaultContainer;
    private LinearLayout categoriesContainer;
    private LinearLayout entriesContainer;
    private LinearLayout categoryListContainer;
    private TextView authTitleText;
    private TextView authSubtitleText;
    private TextView entrySummaryText;
    private TextView emptyStateText;
    private TextView categoryPageSummaryText;
    private TextView emptyCategorySearchText;
    private FloatingActionButton menuFab;
    private TextInputLayout pinInputLayout;
    private TextInputLayout confirmPinInputLayout;
    private TextInputLayout recoveryQuestionInputLayout;
    private TextInputLayout recoveryAnswerInputLayout;
    private TextInputEditText pinEditText;
    private TextInputEditText confirmPinEditText;
    private TextInputEditText recoveryQuestionEditText;
    private TextInputEditText recoveryAnswerEditText;
    private TextInputEditText categorySearchEditText;
    private MaterialButton authActionButton;
    private MaterialButton fingerprintButton;
    private MaterialButton forgotPinButton;
    private MaterialButton factoryResetButton;

    private PinManager pinManager;
    private PasswordCipher passwordCipher;
    private PasswordRepository passwordRepository;
    private BiometricPrompt biometricPrompt;
    private BiometricPrompt.PromptInfo biometricPromptInfo;
    private boolean isFingerprintAvailable;

    private final Set<String> revealedEntryIds = new HashSet<>();
    private final Set<String> expandedCategories = new HashSet<>();
    private boolean isUnlocked;
    private String currentSearchQuery = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        SharedPreferences preferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        pinManager = new PinManager(preferences);
        passwordCipher = new PasswordCipher();
        passwordRepository = new PasswordRepository(preferences, passwordCipher);
        isUnlocked = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_UNLOCKED, false)
                && pinManager.hasPin();

        bindViews();
        setupBiometricAuth();
        setupWindowInsets();
        setupListeners();
        updateAuthCopy();

        if (isUnlocked) {
            showVaultScreen();
        } else {
            showAuthScreen();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_UNLOCKED, isUnlocked);
    }

    private void bindViews() {
        authContainer = findViewById(R.id.authContainer);
        vaultContainer = findViewById(R.id.vaultContainer);
        categoriesContainer = findViewById(R.id.categoriesContainer);
        entriesContainer = findViewById(R.id.entriesContainer);
        categoryListContainer = findViewById(R.id.categoryListContainer);
        authTitleText = findViewById(R.id.authTitleText);
        authSubtitleText = findViewById(R.id.authSubtitleText);
        entrySummaryText = findViewById(R.id.entrySummaryText);
        emptyStateText = findViewById(R.id.emptyStateText);
        categoryPageSummaryText = findViewById(R.id.categoryPageSummaryText);
        emptyCategorySearchText = findViewById(R.id.emptyCategorySearchText);
        menuFab = findViewById(R.id.menuFab);
        pinInputLayout = findViewById(R.id.pinInputLayout);
        confirmPinInputLayout = findViewById(R.id.confirmPinInputLayout);
        recoveryQuestionInputLayout = findViewById(R.id.recoveryQuestionInputLayout);
        recoveryAnswerInputLayout = findViewById(R.id.recoveryAnswerInputLayout);
        pinEditText = findViewById(R.id.pinEditText);
        confirmPinEditText = findViewById(R.id.confirmPinEditText);
        recoveryQuestionEditText = findViewById(R.id.recoveryQuestionEditText);
        recoveryAnswerEditText = findViewById(R.id.recoveryAnswerEditText);
        categorySearchEditText = findViewById(R.id.categorySearchEditText);
        authActionButton = findViewById(R.id.authActionButton);
        fingerprintButton = findViewById(R.id.fingerprintButton);
        forgotPinButton = findViewById(R.id.forgotPinButton);
        factoryResetButton = findViewById(R.id.factoryResetButton);

        MaterialButton addEntryButton = findViewById(R.id.addEntryButton);
        MaterialButton addCategoryButton = findViewById(R.id.addCategoryButton);
        MaterialButton myCategoriesButton = findViewById(R.id.myCategoriesButton);
        MaterialButton lockButton = findViewById(R.id.lockButton);

        addEntryButton.setOnClickListener(view -> showEntryDialog(null));
        addCategoryButton.setOnClickListener(view -> showAddCategoryDialog());
        myCategoriesButton.setOnClickListener(view -> toggleCategoriesSection());
        lockButton.setOnClickListener(view -> lockVault());
    }

    private void setupWindowInsets() {
        View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private void setupListeners() {
        authActionButton.setOnClickListener(view -> handleAuthAction());
        fingerprintButton.setOnClickListener(view -> authenticateWithFingerprint());
        forgotPinButton.setOnClickListener(view -> showForgotPinFlow());
        factoryResetButton.setOnClickListener(view -> showFactoryResetDialog());
        menuFab.setOnClickListener(view -> showMenuOptions());
        categorySearchEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // No-op.
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                refreshCategoriesScreen();
            }

            @Override
            public void afterTextChanged(Editable s) {
                // No-op.
            }
        });
    }

    private void setupBiometricAuth() {
        int canAuthenticate = BiometricManager.from(this)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK);
        isFingerprintAvailable = canAuthenticate == BiometricManager.BIOMETRIC_SUCCESS;

        if (!isFingerprintAvailable) {
            biometricPrompt = null;
            biometricPromptInfo = null;
            return;
        }

        Executor executor = ContextCompat.getMainExecutor(this);
        biometricPrompt = new BiometricPrompt(this, executor, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                super.onAuthenticationSucceeded(result);
                Snackbar.make(findViewById(R.id.root), "Fingerprint verified.", Snackbar.LENGTH_SHORT).show();
                showVaultScreen();
            }

            @Override
            public void onAuthenticationError(int errorCode, CharSequence errString) {
                super.onAuthenticationError(errorCode, errString);
                if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                        && errorCode != BiometricPrompt.ERROR_USER_CANCELED
                        && errorCode != BiometricPrompt.ERROR_CANCELED) {
                    Snackbar.make(findViewById(R.id.root), errString, Snackbar.LENGTH_SHORT).show();
                }
            }
        });

        biometricPromptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Password Manager")
                .setSubtitle("Use your fingerprint to open the vault.")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .setNegativeButtonText("Cancel")
                .build();
    }

    private void authenticateWithFingerprint() {
        if (!pinManager.hasPin()) {
            showMessageDialog("Create your PIN first before using fingerprint unlock.");
            return;
        }

        if (!isFingerprintAvailable || biometricPrompt == null || biometricPromptInfo == null) {
            showMessageDialog("Fingerprint is not available on this device.");
            return;
        }

        biometricPrompt.authenticate(biometricPromptInfo);
    }

    private void updateAuthCopy() {
        boolean hasPin = pinManager.hasPin();

        authTitleText.setText(hasPin ? "Unlock your vault" : "Create your vault");
        authSubtitleText.setText(hasPin
                ? "Login with your PIN number. If you forget it, use your recovery question."
                : "Create a PIN and recovery question so you can protect and reset your vault.");

        confirmPinInputLayout.setVisibility(hasPin ? View.GONE : View.VISIBLE);
        recoveryQuestionInputLayout.setVisibility(hasPin ? View.GONE : View.VISIBLE);
        recoveryAnswerInputLayout.setVisibility(hasPin ? View.GONE : View.VISIBLE);
        authActionButton.setText(hasPin ? "Login with PIN" : "Create vault");
        fingerprintButton.setVisibility(hasPin && isFingerprintAvailable ? View.VISIBLE : View.GONE);
        forgotPinButton.setVisibility(hasPin && pinManager.hasRecoverySetup() ? View.VISIBLE : View.GONE);
        factoryResetButton.setVisibility(hasPin && pinManager.hasRecoverySetup() ? View.VISIBLE : View.GONE);
    }

    private void handleAuthAction() {
        clearAuthErrors();

        String pin = trimmedText(pinEditText);
        if (pin.isEmpty()) {
            pinInputLayout.setError("Enter your PIN number.");
            return;
        }

        if (pin.length() < 4) {
            pinInputLayout.setError("Use at least 4 digits.");
            return;
        }

        if (pinManager.hasPin()) {
            if (pinManager.verifyPin(pin)) {
                showVaultScreen();
                return;
            }

            pinInputLayout.setError("Incorrect PIN. Try again.");
            return;
        }

        String confirmPin = trimmedText(confirmPinEditText);
        String recoveryQuestion = trimmedText(recoveryQuestionEditText);
        String recoveryAnswer = trimmedText(recoveryAnswerEditText);

        if (confirmPin.isEmpty()) {
            confirmPinInputLayout.setError("Confirm your PIN number.");
            return;
        }
        if (!pin.equals(confirmPin)) {
            confirmPinInputLayout.setError("PIN numbers do not match.");
            return;
        }
        if (recoveryQuestion.isEmpty()) {
            recoveryQuestionInputLayout.setError("Enter a recovery question.");
            return;
        }
        if (recoveryAnswer.isEmpty()) {
            recoveryAnswerInputLayout.setError("Enter the recovery answer.");
            return;
        }

        try {
            pinManager.setupPinAndRecovery(pin, recoveryQuestion, recoveryAnswer);
            Snackbar.make(findViewById(R.id.root), "Vault created. You can reset your PIN with the recovery question.", Snackbar.LENGTH_LONG).show();
            showVaultScreen();
        } catch (Exception exception) {
            showMessageDialog("Unable to create the secure vault right now.");
        }
    }

    private void showAuthScreen() {
        isUnlocked = false;
        revealedEntryIds.clear();
        authContainer.setVisibility(View.VISIBLE);
        vaultContainer.setVisibility(View.GONE);
        categoriesContainer.setVisibility(View.GONE);
        updateAuthCopy();
        clearAuthInputs();
        clearAuthErrors();
        currentSearchQuery = "";
    }

    private void showVaultScreen() {
        isUnlocked = true;
        authContainer.setVisibility(View.GONE);
        vaultContainer.setVisibility(View.VISIBLE);
        clearAuthInputs();
        clearAuthErrors();
        refreshEntries();
    }

    private void toggleCategoriesSection() {
        if (!isUnlocked) {
            return;
        }

        if (categoriesContainer.getVisibility() == View.VISIBLE) {
            categoriesContainer.setVisibility(View.GONE);
            categorySearchEditText.setText(null);
            return;
        }

        categoriesContainer.setVisibility(View.VISIBLE);
        refreshCategoriesScreen();
    }

    private void lockVault() {
        showAuthScreen();
    }

    private void refreshEntries() {
        List<PasswordEntry> allEntries = passwordRepository.getEntries();
        List<PasswordEntry> entries = filterEntries(allEntries, currentSearchQuery);
        if (currentSearchQuery.isEmpty()) {
            entrySummaryText.setText(getString(R.string.entry_summary_with_categories, allEntries.size(), passwordRepository.getCategories().size()));
        } else {
            entrySummaryText.setText(getString(
                    R.string.entry_summary_filtered,
                    entries.size(),
                    allEntries.size(),
                    passwordRepository.getCategories().size()
            ));
        }
        emptyStateText.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
        if (entries.isEmpty() && !currentSearchQuery.isEmpty()) {
            emptyStateText.setText(R.string.search_empty_state);
        } else {
            emptyStateText.setText(R.string.default_empty_state);
        }
        entriesContainer.removeAllViews();

        LayoutInflater inflater = LayoutInflater.from(this);
        for (PasswordEntry entry : entries) {
            View itemView = inflater.inflate(R.layout.item_password_entry, entriesContainer, false);
            bindEntryView(itemView, entry);
            entriesContainer.addView(itemView);
        }
    }

    private void bindEntryView(View itemView, PasswordEntry entry) {
        TextView titleText = itemView.findViewById(R.id.titleText);
        TextView categoryText = itemView.findViewById(R.id.categoryText);
        TextView usernameText = itemView.findViewById(R.id.usernameText);
        TextView passwordValueText = itemView.findViewById(R.id.passwordValueText);
        TextView recoveryQuestionText = itemView.findViewById(R.id.recoveryQuestionText);
        TextView recoveryAnswerText = itemView.findViewById(R.id.recoveryAnswerText);
        MaterialButton revealButton = itemView.findViewById(R.id.revealButton);
        MaterialButton copyButton = itemView.findViewById(R.id.copyButton);
        MaterialButton editButton = itemView.findViewById(R.id.editButton);
        MaterialButton deleteButton = itemView.findViewById(R.id.deleteButton);

        titleText.setText(entry.getTitle());
        categoryText.setText(getString(R.string.category_value, entry.getCategory()));
        usernameText.setText(getString(R.string.username_value, entry.getUsername()));
        categoryText.setOnClickListener(view -> {
            currentSearchQuery = entry.getCategory();
            refreshEntries();
            Snackbar.make(
                    findViewById(R.id.root),
                    "Showing category: " + entry.getCategory(),
                    Snackbar.LENGTH_SHORT
            ).show();
        });

        boolean isRevealed = revealedEntryIds.contains(entry.getId());
        if (isRevealed) {
            try {
                passwordValueText.setText(passwordCipher.decrypt(entry.getEncryptedPassword()));
                revealButton.setIconResource(R.drawable.ic_visibility_off);
                revealButton.setContentDescription(getString(R.string.hide_password));
            } catch (Exception exception) {
                passwordValueText.setText(R.string.password_error);
                revealButton.setIconResource(R.drawable.ic_visibility);
                revealButton.setContentDescription(getString(R.string.reveal_password));
            }
        } else {
            passwordValueText.setText(R.string.password_hidden);
            revealButton.setIconResource(R.drawable.ic_visibility);
            revealButton.setContentDescription(getString(R.string.reveal_password));
        }

        editButton.setIconResource(R.drawable.ic_edit);
        deleteButton.setIconResource(R.drawable.ic_delete);

        if (entry.getRecoveryQuestion().isEmpty()) {
            recoveryQuestionText.setVisibility(View.GONE);
        } else {
            recoveryQuestionText.setVisibility(View.VISIBLE);
            recoveryQuestionText.setText(getString(R.string.entry_recovery_question_value, entry.getRecoveryQuestion()));
        }

        if (entry.getRecoveryAnswer().isEmpty()) {
            recoveryAnswerText.setVisibility(View.GONE);
        } else {
            recoveryAnswerText.setVisibility(View.VISIBLE);
            if (isRevealed) {
                recoveryAnswerText.setText(formatRecoveryAnswerText(entry.getRecoveryAnswer()));
            } else {
                recoveryAnswerText.setText(formatRecoveryAnswerText(maskSecret(entry.getRecoveryAnswer())));
            }
        }

        revealButton.setOnClickListener(view -> {
            if (revealedEntryIds.contains(entry.getId())) {
                revealedEntryIds.remove(entry.getId());
                refreshEntries();
                return;
            }

            promptForPin(
                    "Re-enter your PIN number to reveal this password.",
                    () -> {
                        revealedEntryIds.add(entry.getId());
                        refreshEntries();
                    }
            );
        });

        copyButton.setOnClickListener(view -> promptForPin(
                "Re-enter your PIN number to copy this password.",
                () -> copyPasswordToClipboard(entry)
        ));
        editButton.setOnClickListener(view -> showEntryDialog(entry));
        deleteButton.setOnClickListener(view -> showDeleteConfirmation(entry));
    }

    private void copyPasswordToClipboard(PasswordEntry entry) {
        try {
            String password = passwordCipher.decrypt(entry.getEncryptedPassword());
            ClipboardManager clipboardManager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboardManager == null) {
                showMessageDialog("Unable to access the clipboard right now.");
                return;
            }

            ClipData clipData = ClipData.newPlainText(entry.getTitle() + " password", password);
            clipboardManager.setPrimaryClip(clipData);
            Snackbar.make(findViewById(R.id.root), "Password copied to clipboard.", Snackbar.LENGTH_SHORT).show();
        } catch (Exception exception) {
            showMessageDialog("Unable to copy this password right now.");
        }
    }

    private void showEntryDialog(@Nullable PasswordEntry existingEntry) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_entry, null);
        TextInputLayout titleInputLayout = dialogView.findViewById(R.id.titleInputLayout);
        TextInputLayout categoryInputLayout = dialogView.findViewById(R.id.categoryInputLayout);
        TextInputLayout usernameInputLayout = dialogView.findViewById(R.id.usernameInputLayout);
        TextInputLayout passwordInputLayout = dialogView.findViewById(R.id.passwordInputLayout);
        TextInputEditText titleEditText = dialogView.findViewById(R.id.titleEditText);
        AutoCompleteTextView categoryAutoCompleteTextView = dialogView.findViewById(R.id.categoryAutoCompleteTextView);
        TextInputEditText usernameEditText = dialogView.findViewById(R.id.usernameEditText);
        TextInputEditText passwordEditText = dialogView.findViewById(R.id.passwordEditText);
        TextInputEditText recoveryQuestionEditText = dialogView.findViewById(R.id.entryRecoveryQuestionEditText);
        TextInputEditText recoveryAnswerEditText = dialogView.findViewById(R.id.entryRecoveryAnswerEditText);

        List<String> categories = passwordRepository.getCategories();
        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_list_item_1,
                categories
        );
        categoryAutoCompleteTextView.setAdapter(categoryAdapter);

        if (existingEntry != null) {
            titleEditText.setText(existingEntry.getTitle());
            categoryAutoCompleteTextView.setText(existingEntry.getCategory(), false);
            usernameEditText.setText(existingEntry.getUsername());
            recoveryQuestionEditText.setText(existingEntry.getRecoveryQuestion());
            recoveryAnswerEditText.setText(existingEntry.getRecoveryAnswer());
            try {
                passwordEditText.setText(passwordCipher.decrypt(existingEntry.getEncryptedPassword()));
            } catch (Exception exception) {
                passwordEditText.setText("");
            }
        } else if (!categories.isEmpty()) {
            categoryAutoCompleteTextView.setText(categories.get(0), false);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(existingEntry == null ? "Add password entry" : "Edit password entry")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(existingEntry == null ? "Save" : "Update", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    titleInputLayout.setError(null);
                    categoryInputLayout.setError(null);
                    usernameInputLayout.setError(null);
                    passwordInputLayout.setError(null);

                    String title = trimmedText(titleEditText);
                    String category = trimmedText(categoryAutoCompleteTextView);
                    String username = trimmedText(usernameEditText);
                    String password = rawText(passwordEditText);
                    String recoveryQuestion = trimmedText(recoveryQuestionEditText);
                    String recoveryAnswer = trimmedText(recoveryAnswerEditText);

                    boolean hasError = false;
                    if (title.isEmpty()) {
                        titleInputLayout.setError("Enter the title.");
                        hasError = true;
                    }
                    if (category.isEmpty()) {
                        categoryInputLayout.setError("Enter or choose a category.");
                        hasError = true;
                    }
                    if (username.isEmpty()) {
                        usernameInputLayout.setError("Enter the username.");
                        hasError = true;
                    }
                    if (password.isEmpty()) {
                        passwordInputLayout.setError("Enter the password.");
                        hasError = true;
                    }
                    if (hasError) {
                        return;
                    }

                    try {
                        String encryptedPassword = passwordCipher.encrypt(password);
                        PasswordEntry entryToSave = new PasswordEntry(
                                existingEntry == null ? UUID.randomUUID().toString() : existingEntry.getId(),
                                title,
                                category,
                                username,
                                encryptedPassword,
                                recoveryQuestion,
                                recoveryAnswer
                        );
                        passwordRepository.upsert(entryToSave);
                        revealedEntryIds.remove(entryToSave.getId());
                        refreshEntries();
                        refreshCategoriesScreen();
                        Snackbar.make(findViewById(R.id.root), existingEntry == null
                                ? "Entry saved to your vault."
                                : "Entry updated.", Snackbar.LENGTH_SHORT).show();
                        dialog.dismiss();
                    } catch (Exception exception) {
                        showMessageDialog("Unable to save this entry right now.");
                    }
                });
        });

        dialog.show();
    }

    private void showSearchDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_search, null);
        TextInputEditText searchDialogEditText = dialogView.findViewById(R.id.searchDialogEditText);
        searchDialogEditText.setText(currentSearchQuery);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Search entries")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Search", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    currentSearchQuery = rawText(searchDialogEditText).trim();
                    refreshEntries();
                    dialog.dismiss();
                });
        });

        dialog.show();
    }

    private void showChangePinDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_change_pin, null);
        TextInputLayout currentPinInputLayout = dialogView.findViewById(R.id.currentPinInputLayout);
        TextInputLayout newPinInputLayout = dialogView.findViewById(R.id.newPinInputLayout);
        TextInputLayout confirmNewPinInputLayout = dialogView.findViewById(R.id.confirmNewPinInputLayout);
        TextInputEditText currentPinEditText = dialogView.findViewById(R.id.currentPinEditText);
        TextInputEditText newPinEditText = dialogView.findViewById(R.id.newPinEditText);
        TextInputEditText confirmNewPinEditText = dialogView.findViewById(R.id.confirmNewPinEditText);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Change PIN number")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    currentPinInputLayout.setError(null);
                    newPinInputLayout.setError(null);
                    confirmNewPinInputLayout.setError(null);

                    String currentPin = trimmedText(currentPinEditText);
                    String newPin = trimmedText(newPinEditText);
                    String confirmNewPin = trimmedText(confirmNewPinEditText);

                    if (currentPin.isEmpty()) {
                        currentPinInputLayout.setError("Enter your current PIN.");
                        return;
                    }
                    if (!pinManager.verifyPin(currentPin)) {
                        currentPinInputLayout.setError("Current PIN is incorrect.");
                        return;
                    }
                    if (newPin.isEmpty()) {
                        newPinInputLayout.setError("Enter a new PIN.");
                        return;
                    }
                    if (newPin.length() < 4) {
                        newPinInputLayout.setError("Use at least 4 digits.");
                        return;
                    }
                    if (confirmNewPin.isEmpty()) {
                        confirmNewPinInputLayout.setError("Confirm the new PIN.");
                        return;
                    }
                    if (!newPin.equals(confirmNewPin)) {
                        confirmNewPinInputLayout.setError("PIN numbers do not match.");
                        return;
                    }

                    try {
                        pinManager.resetPin(newPin);
                        Snackbar.make(findViewById(R.id.root), "PIN number changed successfully.", Snackbar.LENGTH_LONG).show();
                        dialog.dismiss();
                    } catch (Exception exception) {
                        showMessageDialog("Unable to change the PIN right now.");
                    }
                });
        });

        dialog.show();
    }

    private void showAddCategoryDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_category, null);
        TextInputLayout categoryNameInputLayout = dialogView.findViewById(R.id.categoryNameInputLayout);
        TextInputEditText categoryNameEditText = dialogView.findViewById(R.id.categoryNameEditText);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Add category")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    categoryNameInputLayout.setError(null);
                    String categoryName = trimmedText(categoryNameEditText);
                    if (categoryName.isEmpty()) {
                        categoryNameInputLayout.setError("Enter a category name.");
                        return;
                    }

                    if (!passwordRepository.addCategory(categoryName)) {
                        categoryNameInputLayout.setError("This category already exists.");
                        return;
                    }

                    refreshEntries();
                    refreshCategoriesScreen();
                    Snackbar.make(findViewById(R.id.root), "Category added.", Snackbar.LENGTH_SHORT).show();
                    dialog.dismiss();
                });
        });

        dialog.show();
    }

    private void refreshCategoriesScreen() {
        List<String> categories = passwordRepository.getCategories();
        List<PasswordEntry> entries = passwordRepository.getEntries();
        Map<String, Integer> categoryCounts = buildCategoryCounts(categories, entries);
        categoryPageSummaryText.setText(getString(R.string.saved_secrets_summary, entries.size()));
        renderCategoryCards(categories, categoryCounts, rawText(categorySearchEditText));
    }

    private void showDeleteConfirmation(PasswordEntry entry) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Delete this entry?")
                .setMessage(getString(R.string.delete_message, entry.getTitle()))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialogInterface, which) -> {
                    passwordRepository.delete(entry.getId());
                    revealedEntryIds.remove(entry.getId());
                    refreshEntries();
                    refreshCategoriesScreen();
                    Snackbar.make(findViewById(R.id.root), "Entry deleted.", Snackbar.LENGTH_SHORT).show();
                })
                .create();

        dialog.setOnShowListener(dialogInterface -> swapDialogButtons(dialog));
        dialog.show();
    }

    private void showForgotPinFlow() {
        if (!pinManager.hasRecoverySetup()) {
            showMessageDialog("No recovery question is set up for this vault.");
            return;
        }

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_recovery_answer, null);
        TextView recoveryQuestionText = dialogView.findViewById(R.id.recoveryPromptText);
        TextInputLayout answerInputLayout = dialogView.findViewById(R.id.recoveryAnswerDialogInputLayout);
        TextInputEditText answerEditText = dialogView.findViewById(R.id.recoveryAnswerDialogEditText);
        recoveryQuestionText.setText(getString(R.string.recovery_question_prompt, pinManager.getRecoveryQuestion()));

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Reset PIN")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Verify", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    answerInputLayout.setError(null);
                    String answer = trimmedText(answerEditText);
                    if (answer.isEmpty()) {
                        answerInputLayout.setError("Enter the recovery answer.");
                        return;
                    }
                    if (!pinManager.verifyRecoveryAnswer(answer)) {
                        answerInputLayout.setError("That answer is not correct.");
                        return;
                    }
                    dialog.dismiss();
                    showResetPinDialog();
                });
        });

        dialog.show();
    }

    private void showResetPinDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_reset_pin, null);
        TextInputLayout newPinInputLayout = dialogView.findViewById(R.id.newPinInputLayout);
        TextInputLayout confirmNewPinInputLayout = dialogView.findViewById(R.id.confirmNewPinInputLayout);
        TextInputEditText newPinEditText = dialogView.findViewById(R.id.newPinEditText);
        TextInputEditText confirmNewPinEditText = dialogView.findViewById(R.id.confirmNewPinEditText);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Create a new PIN")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    newPinInputLayout.setError(null);
                    confirmNewPinInputLayout.setError(null);

                    String newPin = trimmedText(newPinEditText);
                    String confirmNewPin = trimmedText(confirmNewPinEditText);

                    if (newPin.isEmpty()) {
                        newPinInputLayout.setError("Enter a new PIN.");
                        return;
                    }
                    if (newPin.length() < 4) {
                        newPinInputLayout.setError("Use at least 4 digits.");
                        return;
                    }
                    if (confirmNewPin.isEmpty()) {
                        confirmNewPinInputLayout.setError("Confirm the new PIN.");
                        return;
                    }
                    if (!newPin.equals(confirmNewPin)) {
                        confirmNewPinInputLayout.setError("PIN numbers do not match.");
                        return;
                    }

                    try {
                        pinManager.resetPin(newPin);
                        Snackbar.make(findViewById(R.id.root), "PIN reset successfully. You can log in now.", Snackbar.LENGTH_LONG).show();
                        dialog.dismiss();
                        showAuthScreen();
                    } catch (Exception exception) {
                        showMessageDialog("Unable to reset the PIN right now.");
                    }
                });
        });

        dialog.show();
    }

    private void showMenuOptions() {
        PopupMenu popupMenu = new PopupMenu(this, menuFab);
        if (isUnlocked) {
            popupMenu.getMenu().add(0, 1, 0, "Search");
            popupMenu.getMenu().add(0, 2, 1, "Change PIN");
            if (!currentSearchQuery.isEmpty()) {
                popupMenu.getMenu().add(0, 3, 2, "Clear search");
            }
        } else if (pinManager.hasRecoverySetup()) {
            popupMenu.getMenu().add(0, 4, 0, "Forgot PIN?");
        } else {
            showMessageDialog("No options are available right now.");
            return;
        }

        popupMenu.setOnMenuItemClickListener(menuItem -> {
            int itemId = menuItem.getItemId();
            if (itemId == 1) {
                showSearchDialog();
                return true;
            }
            if (itemId == 2) {
                showChangePinDialog();
                return true;
            }
            if (itemId == 3) {
                currentSearchQuery = "";
                refreshEntries();
                Snackbar.make(findViewById(R.id.root), "Search cleared.", Snackbar.LENGTH_SHORT).show();
                return true;
            }
            if (itemId == 4) {
                showForgotPinFlow();
                return true;
            }
            return false;
        });
        popupMenu.show();
    }

    private void promptForPin(String message, Runnable onAuthenticated) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_pin, null);
        TextInputLayout dialogPinInputLayout = dialogView.findViewById(R.id.dialogPinInputLayout);
        TextInputEditText dialogPinEditText = dialogView.findViewById(R.id.dialogPinEditText);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Authenticate")
                .setMessage(message)
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Verify", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    dialogPinInputLayout.setError(null);
                    String enteredPin = trimmedText(dialogPinEditText);
                    if (enteredPin.isEmpty()) {
                        dialogPinInputLayout.setError("Enter your PIN number.");
                        return;
                    }
                    if (!pinManager.verifyPin(enteredPin)) {
                        dialogPinInputLayout.setError("Incorrect PIN.");
                        return;
                    }
                    dialog.dismiss();
                    onAuthenticated.run();
                });
        });

        dialog.show();
    }

    private void showMessageDialog(String message) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Password Manager")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showFactoryResetDialog() {
        if (!pinManager.hasRecoverySetup()) {
            showMessageDialog("Set up a recovery question first before using factory reset.");
            return;
        }

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_factory_reset, null);
        TextView factoryResetQuestionText = dialogView.findViewById(R.id.factoryResetQuestionText);
        TextInputLayout factoryResetAnswerInputLayout = dialogView.findViewById(R.id.factoryResetAnswerInputLayout);
        TextInputEditText factoryResetAnswerEditText = dialogView.findViewById(R.id.factoryResetAnswerEditText);
        TextInputLayout confirmResetInputLayout = dialogView.findViewById(R.id.confirmResetInputLayout);
        TextInputEditText confirmResetEditText = dialogView.findViewById(R.id.confirmResetEditText);
        factoryResetQuestionText.setText(pinManager.getRecoveryQuestion());

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Factory reset app")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            Button resetButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            resetButton.setTextColor(getColor(R.color.danger));
            resetButton.setOnClickListener(view -> {
                factoryResetAnswerInputLayout.setError(null);
                confirmResetInputLayout.setError(null);
                String recoveryAnswer = trimmedText(factoryResetAnswerEditText);
                String confirmation = trimmedText(confirmResetEditText);
                if (recoveryAnswer.isEmpty()) {
                    factoryResetAnswerInputLayout.setError("Enter the recovery answer.");
                    return;
                }
                if (!pinManager.verifyRecoveryAnswer(recoveryAnswer)) {
                    factoryResetAnswerInputLayout.setError("That answer is not correct.");
                    return;
                }
                if (!"RESET".equalsIgnoreCase(confirmation)) {
                    confirmResetInputLayout.setError("Type RESET to confirm.");
                    return;
                }

                passwordRepository.clearAll();
                pinManager.clearAll();
                revealedEntryIds.clear();
                currentSearchQuery = "";
                refreshCategoriesScreen();
                dialog.dismiss();
                showAuthScreen();
                Snackbar.make(findViewById(R.id.root), "App reset successfully.", Snackbar.LENGTH_LONG).show();
            });
        });

        dialog.show();
    }

    private Map<String, Integer> buildCategoryCounts(List<String> categories, List<PasswordEntry> entries) {
        Map<String, Integer> categoryCounts = new LinkedHashMap<>();
        for (String category : categories) {
            categoryCounts.put(category, 0);
        }

        for (PasswordEntry entry : entries) {
            String category = entry.getCategory();
            int count = categoryCounts.containsKey(category) ? categoryCounts.get(category) : 0;
            categoryCounts.put(category, count + 1);
        }

        return categoryCounts;
    }

    private void renderCategoryCards(List<String> categories, Map<String, Integer> categoryCounts, String query) {
        categoryListContainer.removeAllViews();
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase();

        LayoutInflater inflater = LayoutInflater.from(this);
        int visibleCount = 0;
        String firstVisibleCategory = null;
        for (String category : categories) {
            List<PasswordEntry> categoryEntries = getEntriesForCategory(passwordRepository.getEntries(), category);
            if (!matchesCategoryQuery(category, categoryEntries, normalizedQuery)) {
                continue;
            }

            View itemView = inflater.inflate(R.layout.item_category_summary, categoryListContainer, false);
            View categoryHeaderCard = itemView.findViewById(R.id.categoryHeaderCard);
            TextView categoryNameText = itemView.findViewById(R.id.categoryNameText);
            TextView categoryCountText = itemView.findViewById(R.id.categoryCountText);
            ImageView categoryChevronIcon = itemView.findViewById(R.id.categoryChevronIcon);
            LinearLayout categoryEntriesPreviewContainer = itemView.findViewById(R.id.categoryEntriesPreviewContainer);

            categoryNameText.setText(category);
            categoryCountText.setText(String.valueOf(categoryCounts.containsKey(category) ? categoryCounts.get(category) : 0));
            if (firstVisibleCategory == null) {
                firstVisibleCategory = category;
            }

            boolean isExpanded = expandedCategories.contains(category);
            categoryEntriesPreviewContainer.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
            categoryChevronIcon.setRotation(isExpanded ? 90f : 270f);
            if (isExpanded) {
                bindCategoryAccordionContent(categoryEntriesPreviewContainer, category, categoryEntries);
            }

            categoryHeaderCard.setOnClickListener(view -> {
                if (expandedCategories.contains(category)) {
                    expandedCategories.remove(category);
                } else {
                    expandedCategories.add(category);
                }
                refreshCategoriesScreen();
            });

            categoryListContainer.addView(itemView);
            visibleCount++;
        }

        if (visibleCount > 0 && firstVisibleCategory != null && expandedCategories.isEmpty()) {
            expandedCategories.add(firstVisibleCategory);
            renderCategoryCards(categories, categoryCounts, query);
            return;
        }

        emptyCategorySearchText.setVisibility(visibleCount == 0 ? View.VISIBLE : View.GONE);
    }

    private boolean matchesCategoryQuery(String category, List<PasswordEntry> categoryEntries, String normalizedQuery) {
        if (normalizedQuery == null || normalizedQuery.isEmpty()) {
            return true;
        }

        if (category.toLowerCase().contains(normalizedQuery)) {
            return true;
        }

        for (PasswordEntry entry : categoryEntries) {
            if (entry.getTitle().toLowerCase().contains(normalizedQuery)) {
                return true;
            }
        }
        return false;
    }

    private List<PasswordEntry> getEntriesForCategory(List<PasswordEntry> entries, String category) {
        List<PasswordEntry> categoryEntries = new ArrayList<>();
        for (PasswordEntry entry : entries) {
            if (entry.getCategory().equalsIgnoreCase(category)) {
                categoryEntries.add(entry);
            }
        }
        return categoryEntries;
    }

    private void bindCategoryAccordionContent(LinearLayout container, String category, List<PasswordEntry> entries) {
        container.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        View accordionContentView = inflater.inflate(R.layout.item_category_accordion_content, container, false);
        TextView categoryMessageText = accordionContentView.findViewById(R.id.categoryMessageText);
        LinearLayout categoryEntryTitlesContainer = accordionContentView.findViewById(R.id.categoryEntryTitlesContainer);
        View renameCategoryAction = accordionContentView.findViewById(R.id.renameCategoryAction);
        View deleteCategoryAction = accordionContentView.findViewById(R.id.deleteCategoryAction);

        if (entries.isEmpty()) {
            categoryMessageText.setText("No passwords in this category");
            categoryMessageText.setVisibility(View.VISIBLE);
            categoryEntryTitlesContainer.setVisibility(View.GONE);
        } else {
            categoryMessageText.setVisibility(View.GONE);
            categoryEntryTitlesContainer.setVisibility(View.VISIBLE);
            for (PasswordEntry entry : entries) {
                View entryItemView = inflater.inflate(
                        R.layout.item_category_entry_file,
                        categoryEntryTitlesContainer,
                        false
                );
                TextView entryTitleText = entryItemView.findViewById(R.id.categoryEntryFileTitleText);
                TextView entryUsernameText = entryItemView.findViewById(R.id.categoryEntryFileUsernameText);
                TextView entryPasswordStateText = entryItemView.findViewById(R.id.categoryEntryFilePasswordStateText);

                entryTitleText.setText(entry.getTitle());
                entryUsernameText.setText(getString(R.string.username_value, entry.getUsername()));
                entryPasswordStateText.setText(R.string.password_hidden);
                entryItemView.setOnClickListener(view -> {
                    currentSearchQuery = entry.getTitle();
                    refreshEntries();
                    Snackbar.make(findViewById(R.id.root), "Showing entry: " + entry.getTitle(), Snackbar.LENGTH_SHORT).show();
                });
                categoryEntryTitlesContainer.addView(entryItemView);
            }
        }

        renameCategoryAction.setOnClickListener(view -> showRenameCategoryDialog(category));
        deleteCategoryAction.setOnClickListener(view -> showDeleteCategoryDialog(category));
        container.addView(accordionContentView);
    }

    private void showRenameCategoryDialog(String category) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_category, null);
        TextInputLayout categoryNameInputLayout = dialogView.findViewById(R.id.categoryNameInputLayout);
        TextInputEditText categoryNameEditText = dialogView.findViewById(R.id.categoryNameEditText);
        categoryNameEditText.setText(category);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Rename category")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                categoryNameInputLayout.setError(null);
                String newCategoryName = trimmedText(categoryNameEditText);
                if (newCategoryName.isEmpty()) {
                    categoryNameInputLayout.setError("Enter a category name.");
                    return;
                }
                if (!passwordRepository.renameCategory(category, newCategoryName)) {
                    categoryNameInputLayout.setError("Unable to rename this category.");
                    return;
                }

                expandedCategories.remove(category);
                expandedCategories.add(newCategoryName);
                refreshEntries();
                refreshCategoriesScreen();
                dialog.dismiss();
                Snackbar.make(findViewById(R.id.root), "Category renamed.", Snackbar.LENGTH_SHORT).show();
            });
        });

        dialog.show();
    }

    private void showDeleteCategoryDialog(String category) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Delete category?")
                .setMessage("This only works when the category has no passwords inside it.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            swapDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                if (!passwordRepository.deleteCategory(category)) {
                    showMessageDialog("Delete all passwords in this category first.");
                    return;
                }

                expandedCategories.remove(category);
                refreshEntries();
                refreshCategoriesScreen();
                dialog.dismiss();
                Snackbar.make(findViewById(R.id.root), "Category deleted.", Snackbar.LENGTH_SHORT).show();
            });
        });

        dialog.show();
    }

    private void swapDialogButtons(AlertDialog dialog) {
        Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Button negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (positiveButton == null || negativeButton == null) {
            return;
        }

        ViewGroup parent = (ViewGroup) positiveButton.getParent();
        if (parent == null) {
            return;
        }

        int positiveIndex = parent.indexOfChild(positiveButton);
        int negativeIndex = parent.indexOfChild(negativeButton);
        if (positiveIndex < 0 || negativeIndex < 0 || positiveIndex < negativeIndex) {
            return;
        }

        parent.removeView(positiveButton);
        parent.removeView(negativeButton);
        parent.addView(positiveButton, negativeIndex);
        parent.addView(negativeButton, positiveIndex);
    }

    private void clearAuthInputs() {
        pinEditText.setText(null);
        confirmPinEditText.setText(null);
        recoveryQuestionEditText.setText(null);
        recoveryAnswerEditText.setText(null);
        categorySearchEditText.setText(null);
    }

    private String maskSecret(String value) {
        int length = Math.max(4, value.length());
        StringBuilder builder = new StringBuilder(length);
        for (int index = 0; index < length; index++) {
            builder.append('*');
        }
        return builder.toString();
    }

    private CharSequence formatRecoveryAnswerText(String answer) {
        String label = "Recovery answer: ";
        SpannableString spannableString = new SpannableString(label + answer);
        spannableString.setSpan(
                new StyleSpan(Typeface.BOLD),
                0,
                spannableString.length(),
                SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE
        );
        return spannableString;
    }

    private void clearAuthErrors() {
        pinInputLayout.setError(null);
        confirmPinInputLayout.setError(null);
        recoveryQuestionInputLayout.setError(null);
        recoveryAnswerInputLayout.setError(null);
    }

    private List<PasswordEntry> filterEntries(List<PasswordEntry> entries, String query) {
        if (query == null || query.trim().isEmpty()) {
            return entries;
        }

        String normalizedQuery = query.trim().toLowerCase();
        List<PasswordEntry> filteredEntries = new ArrayList<>();
        for (PasswordEntry entry : entries) {
            boolean matchesTitle = entry.getTitle().toLowerCase().contains(normalizedQuery);
            boolean matchesCategory = entry.getCategory().toLowerCase().contains(normalizedQuery);
            if (matchesTitle || matchesCategory) {
                filteredEntries.add(entry);
            }
        }
        return filteredEntries;
    }

    private String trimmedText(TextInputEditText editText) {
        return rawText(editText).trim();
    }

    private String trimmedText(AutoCompleteTextView autoCompleteTextView) {
        return autoCompleteTextView.getText() == null ? "" : autoCompleteTextView.getText().toString().trim();
    }

    private String rawText(TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString();
    }
}
