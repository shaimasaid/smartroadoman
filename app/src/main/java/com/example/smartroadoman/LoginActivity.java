package com.example.smartroadoman;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.*;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

public class LoginActivity extends AppCompatActivity {

    private static final String ADMIN_KEY = "MCIT968L";

    private EditText edtEmail, edtPassword, edtAdminCode;
    private Button btnLogin;
    private TextView txtGoRegister;

    private RadioButton rbUser, rbAdmin;

    private FirebaseAuth auth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        rbUser = findViewById(R.id.rbUser);
        rbAdmin = findViewById(R.id.rbAdmin);

        edtAdminCode = findViewById(R.id.edtAdminCode);
        edtEmail = findViewById(R.id.edtEmail);
        edtPassword = findViewById(R.id.edtPassword);

        btnLogin = findViewById(R.id.btnLogin);
        txtGoRegister = findViewById(R.id.txtGoRegister);

        rbAdmin.setOnCheckedChangeListener((b, checked) -> {
            edtAdminCode.setVisibility(checked ? View.VISIBLE : View.GONE);
        });

        txtGoRegister.setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class))
        );

        btnLogin.setOnClickListener(v -> doLogin());
    }

    private void doLogin() {
        String email = edtEmail.getText().toString().trim();
        String pass  = edtPassword.getText().toString().trim();

        boolean wantAdmin = rbAdmin.isChecked();
        String adminCode = edtAdminCode.getText().toString().trim();

        if (TextUtils.isEmpty(email)) { edtEmail.setError("Email required"); return; }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { edtEmail.setError("Invalid email"); return; }
        if (TextUtils.isEmpty(pass)) { edtPassword.setError("Password required"); return; }

        if (wantAdmin && !ADMIN_KEY.equals(adminCode)) {
            edtAdminCode.setError("Wrong admin code");
            return;
        }

        btnLogin.setEnabled(false);

        auth.signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener(res -> {
                    String uid = res.getUser().getUid();

                    db.collection("users").document(uid).get()
                            .addOnSuccessListener(doc -> {
                                btnLogin.setEnabled(true);

                                boolean isAdmin = doc.exists() && Boolean.TRUE.equals(doc.getBoolean("isAdmin"));

                                if (wantAdmin && !isAdmin) {
                                    Toast.makeText(this, "This account is not admin", Toast.LENGTH_SHORT).show();
                                    auth.signOut();
                                    return;
                                }

                                startActivity(new Intent(this, (wantAdmin || isAdmin) ? AdminActivity.class : ReportsActivity.class));
                                finish();
                            })
                            .addOnFailureListener(e -> {
                                btnLogin.setEnabled(true);
                                Toast.makeText(this, "Role check failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                })
                .addOnFailureListener(e -> {
                    btnLogin.setEnabled(true);
                    Toast.makeText(this, "Login failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }
}
