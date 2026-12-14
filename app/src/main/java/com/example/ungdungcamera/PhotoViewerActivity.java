package com.example.ungdungcamera;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class PhotoViewerActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_photo_viewer);

        ImageView ivFullPhoto = findViewById(R.id.ivFullPhoto);
        TextView btnBack = findViewById(R.id.btnBack);
        TextView btnShare = findViewById(R.id.btnShare);
        TextView btnDelete = findViewById(R.id.btnDelete);

        // Nhận đường dẫn (Uri) của ảnh được gửi từ MainActivity
        String uriString = getIntent().getStringExtra("photo_uri");
        Uri photoUri = (uriString != null) ? Uri.parse(uriString) : null;

        if (photoUri != null) {
            ivFullPhoto.setImageURI(photoUri);
        }

        // 1. Nút Quay lại màn hình camera
        btnBack.setOnClickListener(v -> finish());

        // 2. Nút Chia sẻ ảnh
        btnShare.setOnClickListener(v -> {
            if (photoUri == null) return;
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("image/jpeg");
            shareIntent.putExtra(Intent.EXTRA_STREAM, photoUri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "Chia sẻ ảnh qua"));
        });

        // 3. Nút Xóa ảnh khỏi thư viện
        btnDelete.setOnClickListener(v -> {
            if (photoUri == null) return;
            try {
                getContentResolver().delete(photoUri, null, null);
                Toast.makeText(this, "Đã xóa ảnh!", Toast.LENGTH_SHORT).show();
                finish(); // Đóng màn hình xem ảnh quay về camera
            } catch (Exception e) {
                Toast.makeText(this, "Không thể xóa ảnh: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }
}
