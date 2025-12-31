package com.example.smartroadoman;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.*;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;

import com.google.android.gms.maps.*;
import com.google.android.gms.maps.model.*;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import com.google.firebase.storage.*;

import java.util.HashMap;
import java.util.Map;

public class ReportsActivity extends AppCompatActivity implements OnMapReadyCallback {

    private EditText edtTitle, edtDesc;
    private Spinner spType;
    private Button btnAdd, btnLogout, btnMyLocation, btnPickImage;
    private TextView tvReports, tvPickedLocation, tvImageStatus;

    private GoogleMap gMap;
    private FusedLocationProviderClient fused;

    private LatLng pickedLatLng = null;
    private Uri pickedImageUri = null;

    private static final int REQ_LOC = 1001;

    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private FirebaseStorage storage;

    private final ActivityResultLauncher<Intent> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    pickedImageUri = result.getData().getData();
                    if (pickedImageUri != null) {
                        tvImageStatus.setText("Image attached ✅");
                        Toast.makeText(this, "Image selected ✅", Toast.LENGTH_SHORT).show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reports);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        storage = FirebaseStorage.getInstance();

        if (auth.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        spType = findViewById(R.id.spType);
        edtTitle = findViewById(R.id.edtTitle);
        edtDesc = findViewById(R.id.edtDesc);

        btnAdd = findViewById(R.id.btnAdd);
        btnLogout = findViewById(R.id.btnLogout);
        tvReports = findViewById(R.id.tvReports);

        btnMyLocation = findViewById(R.id.btnMyLocation);
        tvPickedLocation = findViewById(R.id.tvPickedLocation);

        btnPickImage = findViewById(R.id.btnPickImage);
        tvImageStatus = findViewById(R.id.tvImageStatus);

        String[] types = new String[]{
                "Road Issue (Pothole)",
                "Traffic Signal",
                "Street Light",
                "Accident",
                "Road Block",
                "Other"
        };
        spType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, types));

        fused = LocationServices.getFusedLocationProviderClient(this);
        SupportMapFragment mapFragment =
                (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.mapFragment);
        if (mapFragment != null) mapFragment.getMapAsync(this);

        btnMyLocation.setOnClickListener(v -> requestAndPickMyLocation());
        btnPickImage.setOnClickListener(v -> pickImageOptional());
        btnAdd.setOnClickListener(v -> addReport());
        btnLogout.setOnClickListener(v -> logoutConfirm());

        listenMyReports();
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        gMap = googleMap;

        gMap.setOnMapClickListener(latLng -> {
            pickedLatLng = latLng;
            gMap.clear();
            gMap.addMarker(new MarkerOptions().position(latLng).title("Report location"));
            gMap.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 15f));
            tvPickedLocation.setText("Picked location: " + latLng.latitude + ", " + latLng.longitude);
            Toast.makeText(this, "Location selected ✅", Toast.LENGTH_SHORT).show();
        });
    }

    private void requestAndPickMyLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQ_LOC);
            return;
        }

        fused.getLastLocation().addOnSuccessListener(loc -> {
            if (loc == null) {
                Toast.makeText(this, "Location not available, tap map to choose.", Toast.LENGTH_SHORT).show();
                return;
            }
            pickedLatLng = new LatLng(loc.getLatitude(), loc.getLongitude());

            if (gMap != null) {
                gMap.clear();
                gMap.addMarker(new MarkerOptions().position(pickedLatLng).title("My location"));
                gMap.animateCamera(CameraUpdateFactory.newLatLngZoom(pickedLatLng, 15f));
            }
            tvPickedLocation.setText("Picked location: " + pickedLatLng.latitude + ", " + pickedLatLng.longitude);
            Toast.makeText(this, "Using your location ✅", Toast.LENGTH_SHORT).show();
        });
    }

    private void pickImageOptional() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        pickImageLauncher.launch(Intent.createChooser(i, "Select Image"));
    }

    private void addReport() {
        String title = edtTitle.getText().toString().trim();
        String desc = edtDesc.getText().toString().trim();

        if (TextUtils.isEmpty(title)) { edtTitle.setError("Title required"); return; }
        if (TextUtils.isEmpty(desc)) { edtDesc.setError("Description required"); return; }
        if (pickedLatLng == null) {
            Toast.makeText(this, "Pick a location (tap map or Use My Location)", Toast.LENGTH_SHORT).show();
            return;
        }

        btnAdd.setEnabled(false);
        tvImageStatus.setText("Submitting report... ⏳");

        if (pickedImageUri == null) {
            saveReportToFirestore(null);
        } else {
            uploadImageThenSave();
        }
    }

    private void uploadImageThenSave() {
        String uid = auth.getCurrentUser().getUid();
        String fileName = "reports/" + uid + "/" + System.currentTimeMillis() + ".jpg";

        Toast.makeText(this, "Uploading image... ⏳", Toast.LENGTH_SHORT).show();

        StorageReference ref = storage.getReference().child(fileName);
        ref.putFile(pickedImageUri)
                .addOnSuccessListener(task -> ref.getDownloadUrl()
                        .addOnSuccessListener(url -> saveReportToFirestore(url.toString()))
                        .addOnFailureListener(e -> {
                            btnAdd.setEnabled(true);
                            tvImageStatus.setText("Get URL failed ❌");
                            Toast.makeText(this, "Get URL failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        })
                )
                .addOnFailureListener(e -> {
                    btnAdd.setEnabled(true);
                    tvImageStatus.setText("Upload failed ❌");
                    Toast.makeText(this, "Upload failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void saveReportToFirestore(String imageUrl) {
        String uid = auth.getCurrentUser().getUid();

        Map<String, Object> r = new HashMap<>();
        r.put("userId", uid);
        r.put("type", spType.getSelectedItem().toString());
        r.put("title", edtTitle.getText().toString().trim());
        r.put("description", edtDesc.getText().toString().trim());
        r.put("lat", pickedLatLng.latitude);
        r.put("lng", pickedLatLng.longitude);
        r.put("imageUrl", imageUrl); // ممكن null
        r.put("status", "Pending");
        r.put("handled", false);
        r.put("createdAt", Timestamp.now());

        db.collection("reports")
                .add(r)
                .addOnSuccessListener(doc -> {
                    btnAdd.setEnabled(true);

                    Toast.makeText(this, "Report submitted successfully ✅🚦", Toast.LENGTH_LONG).show();

                    // Reset form
                    edtTitle.setText("");
                    edtDesc.setText("");
                    pickedImageUri = null;
                    tvImageStatus.setText("No image attached");
                    // (ما نمسح pickedLatLng عشان لو يبي يرسل بلاغ ثاني بنفس المكان)

                })
                .addOnFailureListener(e -> {
                    btnAdd.setEnabled(true);
                    tvImageStatus.setText("Submit failed ❌");
                    Toast.makeText(this, "Save report failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void listenMyReports() {
        String uid = auth.getCurrentUser().getUid();

        db.collection("reports")
                .whereEqualTo("userId", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .addSnapshotListener((snap, e) -> {
                    if (e != null) {
                        tvReports.setText("Load failed: " + e.getMessage());
                        return;
                    }
                    if (snap == null || snap.isEmpty()) {
                        tvReports.setText("No reports yet...");
                        return;
                    }

                    StringBuilder sb = new StringBuilder();
                    int i = 1;
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        sb.append("Report ").append(i++).append("\n");
                        sb.append("Type: ").append(d.getString("type")).append("\n");
                        sb.append("Title: ").append(d.getString("title")).append("\n");
                        sb.append("Description: ").append(d.getString("description")).append("\n");
                        sb.append("Location: ").append(d.getDouble("lat")).append(", ").append(d.getDouble("lng")).append("\n");
                        sb.append("Attachment: ").append(d.getString("imageUrl") == null ? "No image" : "Image attached").append("\n");
                        sb.append("Status: ").append(d.getString("status")).append("\n");
                        sb.append("Handled: ").append(Boolean.TRUE.equals(d.getBoolean("handled")) ? "Yes ✅" : "No").append("\n");
                        sb.append("----------------------\n");
                    }
                    tvReports.setText(sb.toString());
                });
    }

    private void logoutConfirm() {
        new AlertDialog.Builder(this)
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setPositiveButton("Yes", (d, which) -> {
                    auth.signOut();
                    Intent i = new Intent(this, LoginActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                    finish();
                })
                .setNegativeButton("No", (d, which) -> d.dismiss())
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOC) {
            boolean ok = true;
            for (int r : grantResults) ok = ok && (r == PackageManager.PERMISSION_GRANTED);
            if (ok) requestAndPickMyLocation();
            else Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show();
        }
    }
}
