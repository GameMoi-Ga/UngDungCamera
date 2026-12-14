package com.example.ungdungcamera;

import android.Manifest;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.media.Image;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.AspectRatio;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraEffect;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private PreviewView viewFinder;
    private FaceOverlayView faceOverlay;
    private LinearLayout extraToolsBar, filterTray, beautyTray, stickerTray;
    private TextView btnFlash, btnExpandTools, btnQuickFilter, btnSwitchCamera;
    private TextView btnTimer, btnRatio, btnGrid, tvCountdown;
    private TextView btnZoom05, btnZoom1, btnZoom2;
    private TextView modeBeauty, modePhoto, modePortrait, modeSticker;
    private ImageButton btnCapture;
    private ImageView ivGallery;

    private Camera camera;
    private ImageCapture imageCapture;
    private Camera360SurfaceProcessor surfaceProcessor;
    private ExecutorService cameraExecutor;

    private int lensFacing = CameraSelector.LENS_FACING_BACK;
    private int flashMode = ImageCapture.FLASH_MODE_OFF;
    private int aspectRatio = AspectRatio.RATIO_4_3;
    private int timerSeconds = 0;
    private Uri lastPhotoUri;

    private final ActivityResultLauncher<String> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) startCamera();
                else Toast.makeText(this, "Bạn cần cấp quyền Camera!", Toast.LENGTH_LONG).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        cameraExecutor = Executors.newSingleThreadExecutor();
        surfaceProcessor = new Camera360SurfaceProcessor();

        viewFinder = findViewById(R.id.viewFinder);
        faceOverlay = findViewById(R.id.faceOverlay);
        extraToolsBar = findViewById(R.id.extraToolsBar);
        filterTray = findViewById(R.id.filterTray);
        beautyTray = findViewById(R.id.beautyTray);
        stickerTray = findViewById(R.id.stickerTray);

        btnFlash = findViewById(R.id.btnFlash);
        btnExpandTools = findViewById(R.id.btnExpandTools);
        btnQuickFilter = findViewById(R.id.btnQuickFilter);
        btnSwitchCamera = findViewById(R.id.btnSwitchCamera);
        btnTimer = findViewById(R.id.btnTimer);
        btnRatio = findViewById(R.id.btnRatio);
        btnGrid = findViewById(R.id.btnGrid);
        tvCountdown = findViewById(R.id.tvCountdown);

        btnZoom05 = findViewById(R.id.btnZoom05);
        btnZoom1 = findViewById(R.id.btnZoom1);
        btnZoom2 = findViewById(R.id.btnZoom2);

        modeBeauty = findViewById(R.id.modeBeauty);
        modePhoto = findViewById(R.id.modePhoto);
        modePortrait = findViewById(R.id.modePortrait);
        modeSticker = findViewById(R.id.modeSticker);
        btnCapture = findViewById(R.id.btnCapture);
        ivGallery = findViewById(R.id.ivGallery);

        setupControls();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void setupControls() {
        SeekBar seekSmooth = findViewById(R.id.seekSmooth);
        SeekBar seekBright = findViewById(R.id.seekBright);

        // 1. Nút Flash (OFF -> ON -> AUTO)
        btnFlash.setOnClickListener(v -> {
            if (flashMode == ImageCapture.FLASH_MODE_OFF) {
                flashMode = ImageCapture.FLASH_MODE_ON;
                btnFlash.setTextColor(Color.parseColor("#FFD60A"));
                Toast.makeText(this, "Flash: Bật", Toast.LENGTH_SHORT).show();
            } else if (flashMode == ImageCapture.FLASH_MODE_ON) {
                flashMode = ImageCapture.FLASH_MODE_AUTO;
                btnFlash.setTextColor(Color.parseColor("#64D2FF"));
                Toast.makeText(this, "Flash: Tự động", Toast.LENGTH_SHORT).show();
            } else {
                flashMode = ImageCapture.FLASH_MODE_OFF;
                btnFlash.setTextColor(Color.WHITE);
                Toast.makeText(this, "Flash: Tắt", Toast.LENGTH_SHORT).show();
            }
            if (imageCapture != null) imageCapture.setFlashMode(flashMode);
        });

        // 2. Nút mở rộng khay công cụ phụ (⌄)
        btnExpandTools.setOnClickListener(v -> {
            boolean show = extraToolsBar.getVisibility() != View.VISIBLE;
            extraToolsBar.setVisibility(show ? View.VISIBLE : View.GONE);
            btnExpandTools.setText(show ? "⌃" : "⌄");
        });

        // 3. Hẹn giờ (0s -> 3s -> 5s -> 10s)
        btnTimer.setOnClickListener(v -> {
            if (timerSeconds == 0) timerSeconds = 3;
            else if (timerSeconds == 3) timerSeconds = 5;
            else if (timerSeconds == 5) timerSeconds = 10;
            else timerSeconds = 0;
            btnTimer.setText("⏱ " + timerSeconds + "s");
            btnTimer.setTextColor(timerSeconds > 0 ? Color.parseColor("#FFD60A") : Color.WHITE);
        });

        // 4. Đổi tỷ lệ khung hình (4:3 <-> 16:9)
        btnRatio.setOnClickListener(v -> {
            if (aspectRatio == AspectRatio.RATIO_4_3) {
                aspectRatio = AspectRatio.RATIO_16_9;
                btnRatio.setText("16:9");
            } else {
                aspectRatio = AspectRatio.RATIO_4_3;
                btnRatio.setText("4:3");
            }
            startCamera();
        });

        // 5. Bật / tắt Lưới 3x3
        btnGrid.setOnClickListener(v -> {
            boolean next = !faceOverlay.showGrid;
            faceOverlay.setShowGrid(next);
            btnGrid.setText(next ? "Lưới: Bật" : "Lưới: Tắt");
            btnGrid.setTextColor(next ? Color.parseColor("#FFD60A") : Color.WHITE);
        });

        // 6. Nút Lọc màu (góc trên phải)
        btnQuickFilter.setOnClickListener(v -> {
            boolean show = filterTray.getVisibility() != View.VISIBLE;
            hideAllTrays();
            if (show) filterTray.setVisibility(View.VISIBLE);
        });

        // 7. Các chế độ phía dưới: LÀM ĐẸP | ẢNH | CHÂN DUNG | STICKER
        modePhoto.setOnClickListener(v -> {
            highlightMode(modePhoto);
            hideAllTrays();
            surfaceProcessor.getRenderer().portraitMode = 0f;
            surfaceProcessor.getRenderer().beautyLevel = 0f;
            surfaceProcessor.getRenderer().brightnessLevel = 0f;
            faceOverlay.setStickerType(0);
        });

        modeBeauty.setOnClickListener(v -> {
            highlightMode(modeBeauty);
            hideAllTrays();
            beautyTray.setVisibility(View.VISIBLE);
            surfaceProcessor.getRenderer().portraitMode = 0f;
            surfaceProcessor.getRenderer().beautyLevel = seekSmooth.getProgress() / 100f;
            surfaceProcessor.getRenderer().brightnessLevel = seekBright.getProgress() / 100f;
        });

        modePortrait.setOnClickListener(v -> {
            highlightMode(modePortrait);
            hideAllTrays();
            surfaceProcessor.getRenderer().portraitMode = 1f;
            surfaceProcessor.getRenderer().beautyLevel = 0.25f;
            Toast.makeText(this, "Đã bật chế độ Chân dung", Toast.LENGTH_SHORT).show();
        });

        modeSticker.setOnClickListener(v -> {
            highlightMode(modeSticker);
            hideAllTrays();
            stickerTray.setVisibility(View.VISIBLE);
            surfaceProcessor.getRenderer().portraitMode = 0f;
        });

        // 8. Chọn Bộ lọc màu
        TextView[] filterBtns = {
                findViewById(R.id.fltOriginal), findViewById(R.id.fltRosy),
                findViewById(R.id.fltVintage), findViewById(R.id.fltCool), findViewById(R.id.fltBW)
        };
        for (int i = 0; i < filterBtns.length; i++) {
            final int type = i;
            filterBtns[i].setOnClickListener(v -> {
                surfaceProcessor.getRenderer().filterType = type;
                highlightInGroup(filterBtns, type);
            });
        }

        // 9. Thanh trượt Làm đẹp
        seekSmooth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) { surfaceProcessor.getRenderer().beautyLevel = p / 100f; }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        seekBright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) { surfaceProcessor.getRenderer().brightnessLevel = p / 100f; }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        // 10. Chọn Sticker AR
        TextView[] stickerBtns = {
                findViewById(R.id.stkNone), findViewById(R.id.stkGlasses),
                findViewById(R.id.stkCat), findViewById(R.id.stkCrown), findViewById(R.id.stkHeart)
        };
        for (int i = 0; i < stickerBtns.length; i++) {
            final int type = i;
            stickerBtns[i].setOnClickListener(v -> {
                faceOverlay.setStickerType(type);
                highlightInGroup(stickerBtns, type);
            });
        }

        // 11. Cụm Zoom iPhone (.5 | 1x | 2) kèm hiệu ứng đổi nút sáng vàng
        btnZoom05.setOnClickListener(v -> { setZoom(0.5f); highlightZoom(btnZoom05); });
        btnZoom1.setOnClickListener(v -> { setZoom(1.0f); highlightZoom(btnZoom1); });
        btnZoom2.setOnClickListener(v -> { setZoom(2.0f); highlightZoom(btnZoom2); });

        // 12. Nút Chụp (có hỗ trợ đếm ngược Hẹn giờ), Đổi cam & Xem ảnh
        btnCapture.setOnClickListener(v -> {
            if (timerSeconds == 0) takePhoto();
            else startCountdownAndCapture(timerSeconds);
        });

        btnSwitchCamera.setOnClickListener(v -> {
            lensFacing = (lensFacing == CameraSelector.LENS_FACING_BACK)
                    ? CameraSelector.LENS_FACING_FRONT : CameraSelector.LENS_FACING_BACK;
            startCamera();
        });

        ivGallery.setOnClickListener(v -> {
            if (lastPhotoUri != null) {
                Intent intent = new Intent(this, PhotoViewerActivity.class);
                intent.putExtra("photo_uri", lastPhotoUri.toString());
                startActivity(intent);
            } else {
                Toast.makeText(this, "Chưa có ảnh nào vừa chụp!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void highlightZoom(TextView active) {
        TextView[] zooms = {btnZoom05, btnZoom1, btnZoom2};
        String[] normalLabels = {".5", "1", "2"};
        String[] activeLabels = {"0.5x", "1x", "2x"};
        for (int i = 0; i < zooms.length; i++) {
            boolean isSel = (zooms[i] == active);
            zooms[i].setText(isSel ? activeLabels[i] : normalLabels[i]);
            zooms[i].setTextColor(isSel ? Color.parseColor("#FFD60A") : Color.WHITE);
            zooms[i].setTypeface(null, isSel ? Typeface.BOLD : Typeface.NORMAL);
            zooms[i].setBackgroundResource(isSel ? R.drawable.bg_iphone_circle_btn : 0);
        }
    }

    private void startCountdownAndCapture(int seconds) {
        tvCountdown.setVisibility(View.VISIBLE);
        btnCapture.setEnabled(false);
        new CountDownTimer(seconds * 1000L, 1000L) {
            @Override
            public void onTick(long ms) {
                tvCountdown.setText(String.valueOf((ms / 1000L) + 1));
            }

            @Override
            public void onFinish() {
                tvCountdown.setVisibility(View.GONE);
                btnCapture.setEnabled(true);
                takePhoto();
            }
        }.start();
    }

    private void hideAllTrays() {
        filterTray.setVisibility(View.GONE);
        beautyTray.setVisibility(View.GONE);
        stickerTray.setVisibility(View.GONE);
    }

    private void highlightMode(TextView active) {
        TextView[] all = {modeBeauty, modePhoto, modePortrait, modeSticker};
        for (TextView tv : all) {
            tv.setTextColor(tv == active ? Color.parseColor("#FFD60A") : Color.parseColor("#B3FFFFFF"));
        }
    }

    private void highlightInGroup(TextView[] group, int activeIndex) {
        for (int i = 0; i < group.length; i++) {
            group[i].setTextColor(i == activeIndex ? Color.parseColor("#FFD60A") : Color.WHITE);
        }
    }

    private void setZoom(float ratio) {
        if (camera != null && camera.getCameraInfo().getZoomState().getValue() != null) {
            float min = camera.getCameraInfo().getZoomState().getValue().getMinZoomRatio();
            float max = camera.getCameraInfo().getZoomState().getValue().getMaxZoomRatio();
            float safe = Math.max(min, Math.min(ratio, max));
            camera.getCameraControl().setZoomRatio(safe);
            if (ratio < min) {
                Toast.makeText(this, "Camera này hỗ trợ zoom nhỏ nhất " + min + "x", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();

                ResolutionSelector resolutionSelector = new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(new AspectRatioStrategy(aspectRatio, AspectRatioStrategy.FALLBACK_RULE_AUTO))
                        .build();

                Preview preview = new Preview.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .build();
                preview.setSurfaceProvider(viewFinder.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setFlashMode(flashMode)
                        .build();

                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                analysis.setAnalyzer(cameraExecutor, createFaceAnalyzer());

                CameraEffect effect = new CameraEffect(
                        CameraEffect.PREVIEW | CameraEffect.IMAGE_CAPTURE | CameraEffect.VIDEO_CAPTURE,
                        surfaceProcessor.getGlExecutor(),
                        surfaceProcessor,
                        t -> Log.e("CameraEffect", "Effect error", t)
                ) {};

                UseCaseGroup group = new UseCaseGroup.Builder()
                        .addUseCase(preview)
                        .addUseCase(imageCapture)
                        .addUseCase(analysis)
                        .addEffect(effect)
                        .build();

                CameraSelector selector = new CameraSelector.Builder().requireLensFacing(lensFacing).build();
                if (!provider.hasCamera(selector)) selector = CameraSelector.DEFAULT_BACK_CAMERA;

                provider.unbindAll();
                camera = provider.bindToLifecycle(this, selector, group);
            } catch (Exception e) {
                Toast.makeText(this, "Lỗi camera: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void takePhoto() {
        if (imageCapture == null) return;
        if (faceOverlay.stickerType == 0) {
            ImageCapture.OutputFileOptions options = new ImageCapture.OutputFileOptions.Builder(
                    getContentResolver(), MediaStore.Images.Media.EXTERNAL_CONTENT_URI, createPhotoValues()
            ).build();
            imageCapture.takePicture(options, ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
                @Override public void onImageSaved(@NonNull ImageCapture.OutputFileResults out) { onSaved(out.getSavedUri()); }
                @Override public void onError(@NonNull ImageCaptureException exc) {
                    Toast.makeText(MainActivity.this, "Lỗi chụp: " + exc.getMessage(), Toast.LENGTH_SHORT).show();
                }
            });
        } else {
            imageCapture.takePicture(cameraExecutor, new ImageCapture.OnImageCapturedCallback() {
                @Override
                public void onCaptureSuccess(@NonNull ImageProxy image) {
                    try {
                        Bitmap raw = image.toBitmap();
                        Matrix m = new Matrix();
                        m.postRotate(image.getImageInfo().getRotationDegrees());
                        if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                            m.postScale(-1f, 1f, raw.getWidth() / 2f, raw.getHeight() / 2f);
                        }
                        Bitmap rotated = Bitmap.createBitmap(raw, 0, 0, raw.getWidth(), raw.getHeight(), m, true);
                        Bitmap withSticker = faceOverlay.applyStickersToBitmap(rotated);
                        Uri uri = saveBitmap(withSticker);
                        runOnUiThread(() -> onSaved(uri));
                    } catch (Exception e) {
                        runOnUiThread(() -> Toast.makeText(MainActivity.this, "Lỗi lưu sticker: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                    } finally {
                        image.close();
                    }
                }
            });
        }
    }

    private Uri saveBitmap(Bitmap bmp) {
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, createPhotoValues());
        if (uri == null) return null;
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out != null) bmp.compress(Bitmap.CompressFormat.JPEG, 95, out);
        } catch (Exception ignored) {}
        return uri;
    }

    private ContentValues createPhotoValues() {
        String name = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis());
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_" + name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/UngDungCamera");
        return v;
    }

    private void onSaved(Uri uri) {
        lastPhotoUri = uri;
        if (uri != null) ivGallery.setImageURI(uri);
        Toast.makeText(this, "Đã lưu ảnh!", Toast.LENGTH_SHORT).show();
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private ImageAnalysis.Analyzer createFaceAnalyzer() {
        FaceDetector detector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .build());
        return imageProxy -> {
            Image img = imageProxy.getImage();
            if (img != null && faceOverlay.stickerType != 0) {
                int rotation = imageProxy.getImageInfo().getRotationDegrees();
                InputImage input = InputImage.fromMediaImage(img, rotation);
                detector.process(input)
                        .addOnSuccessListener(faces -> faceOverlay.updateFaces(
                                faces,
                                imageProxy.getWidth(),
                                imageProxy.getHeight(),
                                rotation,
                                lensFacing == CameraSelector.LENS_FACING_FRONT))
                        .addOnCompleteListener(t -> imageProxy.close());
            } else {
                imageProxy.close();
            }
        };
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        surfaceProcessor.release();
        cameraExecutor.shutdown();
    }
}
