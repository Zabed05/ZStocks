
package com.zak.zstocks.activities;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.widget.*;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;

import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.FirebaseFirestore;

import com.zak.zstocks.R;
import com.zak.zstocks.model.User;

public class LoginActivity extends AppCompatActivity {

    EditText email, password;
    Button loginBtn, registerBtn;
    TextView googleLoginBtn;

    FirebaseAuth auth;
    FirebaseFirestore db;
    CredentialManager credentialManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        // Initialize views
        email = findViewById(R.id.email);
        password = findViewById(R.id.password);
        loginBtn = findViewById(R.id.loginBtn);
        registerBtn = findViewById(R.id.registerBtn);
        googleLoginBtn = findViewById(R.id.googleLoginBtn);

        // Initialize Firebase
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Initialize Credential Manager
        credentialManager = CredentialManager.create(this);

        // Auto Login
        if (auth.getCurrentUser() != null) {
            openMainActivity();
            return;
        }

        // Email Login
        loginBtn.setOnClickListener(v -> loginUser());

        // Register Screen
        registerBtn.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterActivity.class));
        });

        // Google Login
        googleLoginBtn.setOnClickListener(v -> signInWithGoogle());
    }

    // -----------------------------------
    // EMAIL AND PASSWORD LOGIN
    // -----------------------------------

    private void loginUser() {

        String userEmail = email.getText().toString().trim();
        String userPass = password.getText().toString().trim();

        if (userEmail.isEmpty() || userPass.isEmpty()) {
            Toast.makeText(this, "Enter all fields",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(userEmail).matches()) {
            Toast.makeText(this, "Invalid Email",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        if (userPass.length() < 6) {
            Toast.makeText(this, "Password must be 6+ characters",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        auth.signInWithEmailAndPassword(userEmail, userPass)
                .addOnCompleteListener(task -> {

                    if (task.isSuccessful()) {

                        Toast.makeText(this, "Login Successful",
                                Toast.LENGTH_SHORT).show();

                        openMainActivity();

                    } else {

                        String error = task.getException() != null
                                ? task.getException().getMessage()
                                : "Login failed";

                        Toast.makeText(this, error,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    // -----------------------------------
    // GOOGLE SIGN-IN
    // -----------------------------------

    private void signInWithGoogle() {

        GetGoogleIdOption googleIdOption =
                new GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(
                                getString(R.string.default_web_client_id))
                        .build();

        GetCredentialRequest request =
                new GetCredentialRequest.Builder()
                        .addCredentialOption(googleIdOption)
                        .build();

        credentialManager.getCredentialAsync(
                this,
                request,
                null,
                ContextCompat.getMainExecutor(this),

                new CredentialManagerCallback<GetCredentialResponse,
                        GetCredentialException>() {

                    @Override
                    public void onResult(GetCredentialResponse result) {
                        handleGoogleCredential(result.getCredential());
                    }

                    @Override
                    public void onError(GetCredentialException e) {

                        Toast.makeText(LoginActivity.this,
                                "Google Sign-In Failed: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                    }
                }
        );
    }

    // -----------------------------------
    // HANDLE GOOGLE CREDENTIAL
    // -----------------------------------

    private void handleGoogleCredential(Credential credential) {

        if (credential instanceof CustomCredential) {

            CustomCredential customCredential =
                    (CustomCredential) credential;

            if (GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                    .equals(customCredential.getType())) {

                try {

                    GoogleIdTokenCredential googleCredential =
                            GoogleIdTokenCredential.createFrom(
                                    customCredential.getData());

                    firebaseAuthWithGoogle(
                            googleCredential.getIdToken());

                } catch (Exception e) {

                    Toast.makeText(this,
                            "Invalid Google Credential: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                }

            } else {

                Toast.makeText(this,
                        "Unexpected credential type",
                        Toast.LENGTH_SHORT).show();
            }

        } else {

            Toast.makeText(this,
                    "Google account not selected",
                    Toast.LENGTH_SHORT).show();
        }
    }

    // -----------------------------------
    // FIREBASE GOOGLE AUTHENTICATION
    // -----------------------------------

    private void firebaseAuthWithGoogle(String idToken) {

        AuthCredential credential =
                GoogleAuthProvider.getCredential(idToken, null);

        auth.signInWithCredential(credential)
                .addOnCompleteListener(this, task -> {

                    if (task.isSuccessful()) {

                        FirebaseUser firebaseUser = auth.getCurrentUser();

                        if (firebaseUser != null) {
                            saveGoogleUserToFirestore(firebaseUser);
                        }

                    } else {

                        String error = task.getException() != null
                                ? task.getException().getMessage()
                                : "Firebase authentication failed";

                        Toast.makeText(this,
                                error,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    // -----------------------------------
    // SAVE GOOGLE USER TO FIRESTORE
    // -----------------------------------

    private void saveGoogleUserToFirestore(FirebaseUser firebaseUser) {

        String userId = firebaseUser.getUid();

        db.collection("users")
                .document(userId)
                .get()
                .addOnSuccessListener(documentSnapshot -> {

                    // Existing user: preserve profile and balance
                    if (documentSnapshot.exists()) {

                        Toast.makeText(this,
                                "Welcome back!",
                                Toast.LENGTH_SHORT).show();

                        openMainActivity();

                    } else {

                        // New Google user
                        String userName = firebaseUser.getDisplayName();
                        String userEmail = firebaseUser.getEmail();
                        String userPhone = firebaseUser.getPhoneNumber();

                        if (userName == null || userName.isEmpty()) {
                            userName = "Google User";
                        }

                        if (userEmail == null) {
                            userEmail = "";
                        }

                        if (userPhone == null) {
                            userPhone = "";
                        }

                        User user = new User(
                                userName,
                                userEmail,
                                userPhone,
                                10000
                        );

                        db.collection("users")
                                .document(userId)
                                .set(user)
                                .addOnSuccessListener(unused -> {

                                    Toast.makeText(this,
                                            "Google Login Successful!",
                                            Toast.LENGTH_SHORT).show();

                                    openMainActivity();
                                })
                                .addOnFailureListener(e -> {

                                    Toast.makeText(this,
                                            "Profile Save Failed: "
                                                    + e.getMessage(),
                                            Toast.LENGTH_LONG).show();
                                });
                    }
                })
                .addOnFailureListener(e -> {

                    Toast.makeText(this,
                            "Firestore Error: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    // -----------------------------------
    // OPEN MAIN ACTIVITY
    // -----------------------------------

    private void openMainActivity() {

        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
