package com.example.smartroadoman;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;

public class AdminActivity extends AppCompatActivity {

    private TextView tvAdminReports;
    private Button btnViewReports, btnMarkResolved, btnClearReports, btnLogout;

    private FirebaseAuth auth;
    private FirebaseFirestore db;

    private ListenerRegistration reportsListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        if (auth.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        tvAdminReports = findViewById(R.id.tvAdminReports);
        btnViewReports = findViewById(R.id.btnViewReports);
        btnMarkResolved = findViewById(R.id.btnMarkResolved);
        btnClearReports = findViewById(R.id.btnClearReports);
        btnLogout = findViewById(R.id.btnLogout);

        btnViewReports.setOnClickListener(v -> listenAllReportsSafe());
        btnMarkResolved.setOnClickListener(v -> markLastPendingResolvedAndHandled());
        btnClearReports.setOnClickListener(v -> clearAllReports());
        btnLogout.setOnClickListener(v -> logout());

        // ✅ يعرض تلقائياً أول ما تفتح الصفحة
        listenAllReportsSafe();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (reportsListener != null) {
            reportsListener.remove();
            reportsListener = null;
        }
    }

    /**
     * ✅ Listener "حصين":
     * - يحاول orderBy(createdAt)
     * - إذا فشل (مثلاً createdAt ناقص/نوعه غلط) يسوي fallback ويجيب كل شيء بدون ترتيب
     */
    private void listenAllReportsSafe() {
        // لو كان فيه Listener شغال، نفصله قبل ما نركّب واحد جديد
        if (reportsListener != null) {
            reportsListener.remove();
            reportsListener = null;
        }

        tvAdminReports.setText("Loading reports...");

        // محاولة 1: بالترتيب
        Query q = db.collection("reports")
                .orderBy("createdAt", Query.Direction.DESCENDING);

        reportsListener = q.addSnapshotListener((snap, e) -> {
            if (e != null) {
                // 🔥 fallback
                tvAdminReports.setText("OrderBy failed, loading without sort...\n" + e.getMessage());
                listenAllReportsFallbackNoSort();
                return;
            }

            renderReportsSnap(snap);
        });
    }

    private void listenAllReportsFallbackNoSort() {
        // نفصل القديم لو موجود
        if (reportsListener != null) {
            reportsListener.remove();
            reportsListener = null;
        }

        reportsListener = db.collection("reports")
                .addSnapshotListener((snap, e) -> {
                    if (e != null) {
                        tvAdminReports.setText("Load failed: " + e.getMessage());
                        return;
                    }
                    renderReportsSnap(snap);
                });
    }

    private void renderReportsSnap(QuerySnapshot snap) {
        if (snap == null || snap.isEmpty()) {
            tvAdminReports.setText("No reports yet...");
            Toast.makeText(this, "0 reports", Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(this, snap.size() + " reports loaded ✅", Toast.LENGTH_SHORT).show();

        StringBuilder sb = new StringBuilder();
        int i = 1;

        for (DocumentSnapshot d : snap.getDocuments()) {
            sb.append("Report ").append(i++).append("\n");
            sb.append("DocID: ").append(d.getId()).append("\n");
            sb.append("UserID: ").append(d.getString("userId")).append("\n");
            sb.append("Type: ").append(nvl(d.getString("type"))).append("\n");
            sb.append("Title: ").append(nvl(d.getString("title"))).append("\n");
            sb.append("Status: ").append(nvl(d.getString("status"))).append("\n");
            sb.append("Handled: ").append(Boolean.TRUE.equals(d.getBoolean("handled")) ? "Yes ✅" : "No").append("\n");
            sb.append("----------------------\n");
        }

        tvAdminReports.setText(sb.toString());
    }

    private String nvl(String s) {
        return (s == null) ? "-" : s;
    }

    private void markLastPendingResolvedAndHandled() {
        db.collection("reports")
                .whereEqualTo("status", "Pending")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(1)
                .get()
                .addOnSuccessListener(snap -> {
                    if (snap.isEmpty()) {
                        Toast.makeText(this, "No pending report found", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    DocumentSnapshot d = snap.getDocuments().get(0);
                    d.getReference().update(
                                    "status", "Resolved",
                                    "handled", true
                            )
                            .addOnSuccessListener(v ->
                                    Toast.makeText(this, "Last report updated ✅", Toast.LENGTH_SHORT).show()
                            )
                            .addOnFailureListener(e ->
                                    Toast.makeText(this, "Update failed: " + e.getMessage(), Toast.LENGTH_LONG).show()
                            );
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Query failed: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }

    private void clearAllReports() {
        db.collection("reports").get()
                .addOnSuccessListener(snap -> {
                    if (snap.isEmpty()) {
                        Toast.makeText(this, "No reports to clear", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    WriteBatch batch = db.batch();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        batch.delete(d.getReference());
                    }
                    batch.commit()
                            .addOnSuccessListener(v ->
                                    Toast.makeText(this, "All reports cleared ✅", Toast.LENGTH_SHORT).show()
                            )
                            .addOnFailureListener(e ->
                                    Toast.makeText(this, "Clear failed: " + e.getMessage(), Toast.LENGTH_LONG).show()
                            );
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Load failed: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }

    private void logout() {
        auth.signOut();
        Intent i = new Intent(this, LoginActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
