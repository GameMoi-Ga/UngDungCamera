package com.example.ungdungcamera;

import android.graphics.SurfaceTexture;
import android.opengl.EGLSurface;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.camera.core.SurfaceOutput;
import androidx.camera.core.SurfaceProcessor;
import androidx.camera.core.SurfaceRequest;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;

public class Camera360SurfaceProcessor implements SurfaceProcessor, SurfaceTexture.OnFrameAvailableListener {

    private final HandlerThread glThread = new HandlerThread("Camera360GL");
    private final Handler glHandler;
    private final Executor glExecutor;
    private final BeautyFilterRenderer renderer = new BeautyFilterRenderer();

    private SurfaceTexture inputTexture;
    private Surface inputSurface;
    private final Map<SurfaceOutput, EGLSurface> outputs = new HashMap<>();
    private final float[] texMatrix = new float[16];
    private final float[] transformMatrix = new float[16];
    private boolean initialized = false;
    private boolean released = false;

    public Camera360SurfaceProcessor() {
        glThread.start();
        glHandler = new Handler(glThread.getLooper());
        glExecutor = glHandler::post;
        glHandler.post(() -> {
            renderer.init();
            initialized = true;
        });
    }

    public Executor getGlExecutor() { return glExecutor; }
    public BeautyFilterRenderer getRenderer() { return renderer; }

    @Override
    public void onInputSurface(@NonNull SurfaceRequest request) {
        glHandler.post(() -> {
            if (released) { request.willNotProvideSurface(); return; }
            SurfaceTexture st = new SurfaceTexture(renderer.getExternalTextureId());
            st.setDefaultBufferSize(request.getResolution().getWidth(), request.getResolution().getHeight());
            st.setOnFrameAvailableListener(this, glHandler);
            Surface s = new Surface(st);
            inputTexture = st;
            inputSurface = s;
            request.provideSurface(s, glExecutor, res -> {
                st.setOnFrameAvailableListener(null);
                st.release();
                s.release();
            });
        });
    }

    @Override
    public void onOutputSurface(@NonNull SurfaceOutput surfaceOutput) {
        glHandler.post(() -> {
            if (released) { surfaceOutput.close(); return; }
            Surface s = surfaceOutput.getSurface(glExecutor, event -> {
                if (event.getEventCode() == SurfaceOutput.Event.EVENT_REQUEST_CLOSE) {
                    EGLSurface eglSurf = outputs.remove(surfaceOutput);
                    if (eglSurf != null) renderer.destroyWindowSurface(eglSurf);
                    surfaceOutput.close();
                }
            });
            outputs.put(surfaceOutput, renderer.createWindowSurface(s));
        });
    }

    @Override
    public void onFrameAvailable(SurfaceTexture st) {
        if (released || !initialized) return;
        st.updateTexImage();
        st.getTransformMatrix(texMatrix);
        for (Map.Entry<SurfaceOutput, EGLSurface> entry : outputs.entrySet()) {
            SurfaceOutput out = entry.getKey();
            out.updateTransformMatrix(transformMatrix, texMatrix);
            Size size = out.getSize();
            renderer.render(entry.getValue(), size.getWidth(), size.getHeight(), transformMatrix);
        }
    }

    public void release() {
        glHandler.post(() -> {
            if (released) return;
            released = true;
            for (Map.Entry<SurfaceOutput, EGLSurface> e : outputs.entrySet()) {
                renderer.destroyWindowSurface(e.getValue());
                e.getKey().close();
            }
            outputs.clear();
            if (inputTexture != null) inputTexture.release();
            if (inputSurface != null) inputSurface.release();
            renderer.release();
            glThread.quitSafely();
        });
    }
}
