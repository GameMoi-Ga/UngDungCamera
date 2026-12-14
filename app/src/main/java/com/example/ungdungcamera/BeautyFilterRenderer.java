package com.example.ungdungcamera;

import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

public class BeautyFilterRenderer {

    private static final String VERTEX_SHADER =
            "attribute vec4 aPosition;\n" +
                    "attribute vec4 aTexCoord;\n" +
                    "uniform mat4 uTexMatrix;\n" +
                    "varying vec2 vTexCoord;\n" +
                    "void main() {\n" +
                    "    gl_Position = aPosition;\n" +
                    "    vTexCoord = (uTexMatrix * aTexCoord).xy;\n" +
                    "}";

    private static final String FRAGMENT_SHADER =
            "#extension GL_OES_EGL_image_external : require\n" +
                    "precision mediump float;\n" +
                    "varying vec2 vTexCoord;\n" +
                    "uniform samplerExternalOES sTexture;\n" +
                    "uniform float uBeautyLevel;\n" +
                    "uniform float uBrightness;\n" +
                    "uniform float uPortraitMode;\n" +
                    "uniform int uFilterType;\n" +
                    "void main() {\n" +
                    "    vec4 color = texture2D(sTexture, vTexCoord);\n" +
                    "    // 1. Lam min da (Beauty)\n" +
                    "    if (uBeautyLevel > 0.01) {\n" +
                    "        vec2 d = vec2(0.003, 0.003);\n" +
                    "        vec3 blur = (color.rgb * 2.0\n" +
                    "            + texture2D(sTexture, vTexCoord + vec2(-d.x, -d.y)).rgb\n" +
                    "            + texture2D(sTexture, vTexCoord + vec2( d.x, -d.y)).rgb\n" +
                    "            + texture2D(sTexture, vTexCoord + vec2(-d.x,  d.y)).rgb\n" +
                    "            + texture2D(sTexture, vTexCoord + vec2( d.x,  d.y)).rgb) / 6.0;\n" +
                    "        float diff = length(color.rgb - blur);\n" +
                    "        float w = smoothstep(0.18, 0.02, diff) * uBeautyLevel * 0.8;\n" +
                    "        color.rgb = mix(color.rgb, blur, w);\n" +
                    "    }\n" +
                    "    // 2. Sang da\n" +
                    "    if (uBrightness > 0.01) {\n" +
                    "        color.rgb = clamp(color.rgb + vec3(uBrightness * 0.12), 0.0, 1.0);\n" +
                    "    }\n" +
                    "    // 3. Che do Chan dung (lam mo vien hau canh + ton chu the o giua)\n" +
                    "    if (uPortraitMode > 0.5) {\n" +
                    "        float dist = length(vTexCoord - vec2(0.5, 0.5));\n" +
                    "        float blurMask = smoothstep(0.26, 0.55, dist);\n" +
                    "        vec2 bd = vec2(0.008, 0.008) * blurMask;\n" +
                    "        vec3 bgBlur = (texture2D(sTexture, vTexCoord + vec2(-bd.x, -bd.y)).rgb\n" +
                    "            + texture2D(sTexture, vTexCoord + vec2( bd.x, -bd.y)).rgb\n" +
                    "            + texture2D(sTexture, vTexCoord + vec2(-bd.x,  bd.y)).rgb\n" +
                    "            + texture2D(sTexture, vTexCoord + vec2( bd.x,  bd.y)).rgb) * 0.25;\n" +
                    "        color.rgb = mix(color.rgb, bgBlur * 0.92, blurMask * 0.85);\n" +
                    "    }\n" +
                    "    // 4. Bo loc mau kieu Camera360\n" +
                    "    if (uFilterType == 1) { // Hong hao (Rosy)\n" +
                    "        color.r = clamp(color.r * 1.09 + 0.03, 0.0, 1.0);\n" +
                    "        color.b = clamp(color.b * 1.04 + 0.02, 0.0, 1.0);\n" +
                    "    } else if (uFilterType == 2) { // Vintage\n" +
                    "        float r = color.r * 0.88 + color.g * 0.22 + color.b * 0.08;\n" +
                    "        float g = color.r * 0.12 + color.g * 0.82 + color.b * 0.10;\n" +
                    "        float b = color.r * 0.06 + color.g * 0.12 + color.b * 0.72;\n" +
                    "        color.rgb = clamp(vec3(r, g, b), 0.0, 1.0);\n" +
                    "    } else if (uFilterType == 3) { // Trong treo (Cool)\n" +
                    "        color.r = clamp(color.r * 0.92, 0.0, 1.0);\n" +
                    "        color.b = clamp(color.b * 1.14 + 0.03, 0.0, 1.0);\n" +
                    "    } else if (uFilterType == 4) { // Den trang (B&W)\n" +
                    "        float gray = dot(color.rgb, vec3(0.299, 0.587, 0.114));\n" +
                    "        color.rgb = vec3(clamp((gray - 0.5) * 1.15 + 0.5, 0.0, 1.0));\n" +
                    "    }\n" +
                    "    gl_FragColor = color;\n" +
                    "}";

    private EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
    private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private EGLConfig eglConfig;
    private EGLSurface tempSurface = EGL14.EGL_NO_SURFACE;
    private int program = 0;
    private int externalTextureId = -1;

    private int aPositionLoc, aTexCoordLoc, uTexMatrixLoc, uBeautyLoc, uBrightLoc, uPortraitLoc, uFilterLoc;

    public volatile float beautyLevel = 0f;
    public volatile float brightnessLevel = 0f;
    public volatile float portraitMode = 0f;
    public volatile int filterType = 0; // 0: Goc, 1: Hong hao, 2: Vintage, 3: Trong treo, 4: Den trang

    private final FloatBuffer vertexBuffer = createBuffer(new float[]{-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f});
    private final FloatBuffer texCoordBuffer = createBuffer(new float[]{0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f});

    public int getExternalTextureId() { return externalTextureId; }

    public void init() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] ver = new int[2];
        EGL14.eglInitialize(eglDisplay, ver, 0, ver, 1);

        int[] attribs = {
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE
        };
        EGLConfig[] configs = new EGLConfig[1];
        EGL14.eglChooseConfig(eglDisplay, attribs, 0, configs, 0, 1, new int[1], 0);
        eglConfig = configs[0];

        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT,
                new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        tempSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig,
                new int[]{EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
        EGL14.eglMakeCurrent(eglDisplay, tempSurface, tempSurface, eglContext);

        int vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, vs);
        GLES20.glAttachShader(program, fs);
        GLES20.glLinkProgram(program);

        aPositionLoc = GLES20.glGetAttribLocation(program, "aPosition");
        aTexCoordLoc = GLES20.glGetAttribLocation(program, "aTexCoord");
        uTexMatrixLoc = GLES20.glGetUniformLocation(program, "uTexMatrix");
        uBeautyLoc = GLES20.glGetUniformLocation(program, "uBeautyLevel");
        uBrightLoc = GLES20.glGetUniformLocation(program, "uBrightness");
        uPortraitLoc = GLES20.glGetUniformLocation(program, "uPortraitMode");
        uFilterLoc = GLES20.glGetUniformLocation(program, "uFilterType");

        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        externalTextureId = tex[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, externalTextureId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    public EGLSurface createWindowSurface(Surface surface) {
        return EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, new int[]{EGL14.EGL_NONE}, 0);
    }

    public void destroyWindowSurface(EGLSurface eglSurface) {
        if (eglSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(eglDisplay, tempSurface, tempSurface, eglContext);
            EGL14.eglDestroySurface(eglDisplay, eglSurface);
        }
    }

    public void render(EGLSurface eglSurface, int width, int height, float[] texMatrix) {
        if (eglSurface == EGL14.EGL_NO_SURFACE) return;
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext);
        GLES20.glViewport(0, 0, width, height);
        GLES20.glUseProgram(program);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, externalTextureId);

        GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0);
        GLES20.glUniform1f(uBeautyLoc, beautyLevel);
        GLES20.glUniform1f(uBrightLoc, brightnessLevel);
        GLES20.glUniform1f(uPortraitLoc, portraitMode);
        GLES20.glUniform1i(uFilterLoc, filterType);

        GLES20.glEnableVertexAttribArray(aPositionLoc);
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer);
        GLES20.glEnableVertexAttribArray(aTexCoordLoc);
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPositionLoc);
        GLES20.glDisableVertexAttribArray(aTexCoordLoc);
        EGL14.eglSwapBuffers(eglDisplay, eglSurface);
    }

    public void release() {
        if (program != 0) GLES20.glDeleteProgram(program);
        if (externalTextureId != -1) GLES20.glDeleteTextures(1, new int[]{externalTextureId}, 0);
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (tempSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, tempSurface);
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext);
            EGL14.eglTerminate(eglDisplay);
        }
    }

    private int compileShader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        return s;
    }

    private FloatBuffer createBuffer(float[] data) {
        FloatBuffer b = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(data).position(0);
        return b;
    }
}
