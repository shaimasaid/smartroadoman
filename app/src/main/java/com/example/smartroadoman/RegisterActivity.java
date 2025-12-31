package com.example.smartroadoman;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.*;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class RegisterActivity extends AppCompatActivity {

    private static final String ADMIN_KEY = "MCIT968L";

    private EditText edtFullName, edtEmail, edtPhone, edtPassword, edtConfirm, edtSecretKey;
    private Button btnRegister;
    private TextView txtGoLogin;

    private RadioButton rbRegUser, rbRegAdmin;

    private FirebaseAuth auth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        rbRegUser = findViewById(R.id.rbRegUser);
        rbRegAdmin = findViewById(R.id.rbRegAdmin);

        edtSecretKey = findViewById(R.id.edtSecretKey);
        edtFullName = findViewById(R.id.edtFullName);
        edtEmail = findViewById(R.id.edtEmail);
        edtPhone = findViewById(R.id.edtPhone);
        edtPassword = findViewById(R.id.edtPassword);
        edtConfirm = findViewById(R.id.edtConfirm);

        btnRegister = findViewById(R.id.btnRegister);
        txtGoLogin = findViewById(R.id.txtGoLogin);

        // ✅ إظهار حقل Secret Key لما يختار Admin
        rbRegAdmin.setOnCheckedChangeListener((b, checked) -> {
            edtSecretKey.setVisibility(checked ? View.VISIBLE : View.GONE);
        });

        txtGoLogin.setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });

        btnRegister.setOnClickListener(v -> doRegister());
    }

    private void doRegister() {
        String full = edtFullName.getText().toString().trim();
        String email = edtEmail.getText().toString().trim();
        String phone = edtPhone.getText().toString().trim();
        String pass = edtPassword.getText().toString().trim();
        String conf = edtConfirm.getText().toString().trim();

        boolean wantAdmin = rbRegAdmin.isChecked();
        String secret = edtSecretKey.getText().toString().trim();

        if (TextUtils.isEmpty(full)) { edtFullName.setError("Full name required"); return; }
        if (TextUtils.isEmpty(email)) { edtEmail.setError("Email required"); return; }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { edtEmail.setError("Invalid email"); return; }
        if (TextUtils.isEmpty(phone)) { edtPhone.setError("Phone required"); return; }
        if (TextUtils.isEmpty(pass)) { edtPassword.setError("Password required"); return; }
        if (pass.length() < 6) { edtPassword.setError("Min 6 characters"); return; }
        if (!pass.equals(conf)) { edtConfirm.setError("Passwords not match"); return; }

        if (wantAdmin && !ADMIN_KEY.equals(secret)) {
            edtSecretKey.setError("Wrong admin key");
            return;
        }

        btnRegister.setEnabled(false);

        auth.createUserWithEmailAndPassword(email, pass)
                .addOnSuccessListener(result -> {
                    FirebaseUser user = result.getUser();
                    if (user == null) { btnRegister.setEnabled(true); return; }

                    Map<String, Object> u = new HashMap<>();
                    u.put("fullName", full);
                    u.put("email", email);
                    u.put("phone", phone);
                    u.put("isAdmin", wantAdmin);

                    db.collection("users").document(user.getUid())
                            .set(u)
                            .addOnSuccessListener(v -> {
                                Toast.makeText(this, "Account created ✅", Toast.LENGTH_SHORT).show();
                                startActivity(new Intent(this, LoginActivity.class));
                                finish();
                            })
                            .addOnFailureListener(e -> {
                                btnRegister.setEnabled(true);
                                Toast.makeText(this, "Save profile failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                })
                .addOnFailureListener(e -> {
                    btnRegister.setEnabled(true);
                    Toast.makeText(this, "Register failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }
}
