package com.example.ungdungcamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceLandmark;

import java.util.Collections;
import java.util.List;
import androidx.annotation.AnyThread;


public class FaceOverlayView extends View {

    // 0: Tat, 1: Kinh ram, 2: Tai meo, 3: Vuong mien, 4: Ma tim
    public volatile int stickerType = 0;
    public boolean showGrid = false;
    private final Paint gridPaint = new Paint();


    private List<Face> faces = Collections.emptyList();
    private int imgWidth = 1, imgHeight = 1;
    private boolean mirror = false;

    public FaceOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        gridPaint.setColor(Color.parseColor("#66FFFFFF"));
        gridPaint.setStrokeWidth(2f);
    }
    public void setShowGrid(boolean show) {
        this.showGrid = show;
        postInvalidate();
    }

    public void setStickerType(int type) {
        this.stickerType = type;
        postInvalidate();
    }

    // Nhận thêm rotationDegrees để chỉ đảo width/height khi góc xoay là 90 hoặc 270
    public void updateFaces(List<Face> newFaces, int w, int h, int rotationDegrees, boolean isFront) {
        this.faces = newFaces;
        if (rotationDegrees == 90 || rotationDegrees == 270) {
            this.imgWidth = h;
            this.imgHeight = w;
        } else {
            this.imgWidth = w;
            this.imgHeight = h;
        }
        this.mirror = isFront;
        postInvalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (showGrid) {
            float w = getWidth(), h = getHeight();
            canvas.drawLine(w / 3f, 0f, w / 3f, h, gridPaint);
            canvas.drawLine(2f * w / 3f, 0f, 2f * w / 3f, h, gridPaint);
            canvas.drawLine(0f, h / 3f, w, h / 3f, gridPaint);
            canvas.drawLine(0f, 2f * h / 3f, w, 2f * h / 3f, gridPaint);
        }
        if (stickerType != 0 && !faces.isEmpty()) {
            drawStickers(canvas, getWidth(), getHeight());
        }
    }



    @AnyThread
    public Bitmap applyStickersToBitmap(Bitmap src) {
        if (stickerType == 0 || faces.isEmpty()) return src;
        Bitmap out = src.copy(Bitmap.Config.ARGB_8888, true);
        drawStickers(new Canvas(out), out.getWidth(), out.getHeight());
        return out;
    }

    private void drawStickers(Canvas canvas, float cw, float ch) {
        // Tính tỷ lệ FILL_CENTER khớp 100% với PreviewView của CameraX
        float scale = Math.max(cw / Math.max(imgWidth, 1), ch / Math.max(imgHeight, 1));
        float offsetX = (cw - imgWidth * scale) / 2f;
        float offsetY = (ch - imgHeight * scale) / 2f;

        for (Face face : faces) {
            float roll = mirror ? -face.getHeadEulerAngleZ() : face.getHeadEulerAngleZ();
            Rect box = face.getBoundingBox();

            if (stickerType == 1) { // Kính râm
                FaceLandmark le = face.getLandmark(FaceLandmark.LEFT_EYE);
                FaceLandmark re = face.getLandmark(FaceLandmark.RIGHT_EYE);
                if (le != null && re != null) {
                    float lx = mapX(le.getPosition().x, cw, scale, offsetX);
                    float rx = mapX(re.getPosition().x, cw, scale, offsetX);
                    float ly = mapY(le.getPosition().y, scale, offsetY);
                    float ry = mapY(re.getPosition().y, scale, offsetY);
                    float cx = (lx + rx) / 2f;
                    float cy = (ly + ry) / 2f;
                    float dist = Math.max(Math.abs(rx - lx), 60f);

                    canvas.save();
                    canvas.rotate(roll, cx, cy);
                    Paint lens = new Paint(Paint.ANTI_ALIAS_FLAG);
                    lens.setColor(Color.parseColor("#DD111111"));
                    Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
                    frame.setColor(Color.parseColor("#FFD60A"));
                    frame.setStyle(Paint.Style.STROKE);
                    frame.setStrokeWidth(dist * 0.08f);

                    float h = dist * 0.55f;
                    RectF r1 = new RectF(cx - dist * 0.95f, cy - h / 2, cx - dist * 0.1f, cy + h / 2);
                    RectF r2 = new RectF(cx + dist * 0.1f, cy - h / 2, cx + dist * 0.95f, cy + h / 2);
                    canvas.drawRoundRect(r1, 18f, 18f, lens);
                    canvas.drawRoundRect(r2, 18f, 18f, lens);
                    canvas.drawRoundRect(r1, 18f, 18f, frame);
                    canvas.drawRoundRect(r2, 18f, 18f, frame);
                    canvas.drawLine(r1.right, cy, r2.left, cy, frame);
                    canvas.restore();
                }
            } else if (stickerType == 2) { // Tai mèo
                float cx = mapX(box.exactCenterX(), cw, scale, offsetX);
                float topY = mapY(box.top, scale, offsetY);
                float fw = box.width() * scale;
                float eh = fw * 0.38f;
                canvas.save();
                canvas.rotate(roll, cx, topY);
                Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG); dark.setColor(Color.parseColor("#212121"));
                Paint pink = new Paint(Paint.ANTI_ALIAS_FLAG); pink.setColor(Color.parseColor("#FF80AB"));
                drawTri(canvas, cx - fw * 0.36f, topY - eh, cx - fw * 0.52f, topY + eh * 0.15f, cx - fw * 0.14f, topY, dark);
                drawTri(canvas, cx - fw * 0.36f, topY - eh * 0.7f, cx - fw * 0.45f, topY, cx - fw * 0.22f, topY, pink);
                drawTri(canvas, cx + fw * 0.36f, topY - eh, cx + fw * 0.52f, topY + eh * 0.15f, cx + fw * 0.14f, topY, dark);
                drawTri(canvas, cx + fw * 0.36f, topY - eh * 0.7f, cx + fw * 0.45f, topY, cx + fw * 0.22f, topY, pink);
                canvas.restore();
            } else if (stickerType == 3) { // Vương miện
                float cx = mapX(box.exactCenterX(), cw, scale, offsetX);
                float topY = mapY(box.top, scale, offsetY);
                float w = box.width() * scale * 0.65f, h = w * 0.5f;
                canvas.save();
                canvas.rotate(roll, cx, topY);
                Paint gold = new Paint(Paint.ANTI_ALIAS_FLAG); gold.setColor(Color.parseColor("#FFD60A"));
                Path p = new Path();
                p.moveTo(cx - w / 2, topY); p.lineTo(cx - w * 0.4f, topY - h * 0.75f);
                p.lineTo(cx - w * 0.18f, topY - h * 0.35f); p.lineTo(cx, topY - h);
                p.lineTo(cx + w * 0.18f, topY - h * 0.35f); p.lineTo(cx + w * 0.4f, topY - h * 0.75f);
                p.lineTo(cx + w / 2, topY); p.close();
                canvas.drawPath(p, gold);
                canvas.restore();
            } else if (stickerType == 4) { // Má tim
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(Color.parseColor("#CCFF4081"));
                p.setTextSize(Math.max(box.width() * scale * 0.22f, 36f));
                p.setTextAlign(Paint.Align.CENTER);
                FaceLandmark lc = face.getLandmark(FaceLandmark.LEFT_CHEEK);
                FaceLandmark rc = face.getLandmark(FaceLandmark.RIGHT_CHEEK);
                if (lc != null) canvas.drawText("♥", mapX(lc.getPosition().x, cw, scale, offsetX), mapY(lc.getPosition().y, scale, offsetY), p);
                if (rc != null) canvas.drawText("♥", mapX(rc.getPosition().x, cw, scale, offsetX), mapY(rc.getPosition().y, scale, offsetY), p);
            }
        }
    }

    private float mapX(float x, float cw, float scale, float offsetX) {
        float mapped = x * scale + offsetX;
        return mirror ? (cw - mapped) : mapped;
    }

    private float mapY(float y, float scale, float offsetY) {
        return y * scale + offsetY;
    }

    private void drawTri(Canvas c, float x1, float y1, float x2, float y2, float x3, float y3, Paint p) {
        Path path = new Path();
        path.moveTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3); path.close();
        c.drawPath(path, p);
    }
}
