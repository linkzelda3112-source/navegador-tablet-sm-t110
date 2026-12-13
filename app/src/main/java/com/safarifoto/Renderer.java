package com.safarifoto;

import android.content.Context;
import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Dibuja el mundo con OpenGL ES 2.0: color por vertice, luz simple y niebla. */
final class Renderer implements GLSurfaceView.Renderer {
    private static final float[] SKY = {.62f, .80f, .95f};

    private static final String VS =
            "uniform mat4 uMVP; uniform mat4 uModel; uniform vec3 uCam; uniform vec3 uSun;\n"
                    + "uniform float uFogNear; uniform float uFogFar;\n"
                    + "attribute vec3 aPos; attribute vec3 aNor; attribute vec3 aCol;\n"
                    + "varying vec3 vCol; varying float vFog;\n"
                    + "void main() {\n"
                    + "  vec4 wp = uModel * vec4(aPos, 1.0);\n"
                    + "  vec3 n = normalize((uModel * vec4(aNor, 0.0)).xyz);\n"
                    + "  float d = max(dot(n, uSun), 0.0);\n"
                    + "  vCol = aCol * (0.50 + 0.62 * d);\n"
                    + "  vFog = clamp((distance(wp.xyz, uCam) - uFogNear) / (uFogFar - uFogNear), 0.0, 1.0);\n"
                    + "  gl_Position = uMVP * vec4(aPos, 1.0);\n"
                    + "}\n";
    private static final String FS =
            "precision mediump float;\n"
                    + "uniform vec3 uFogCol; varying vec3 vCol; varying float vFog;\n"
                    + "void main() { gl_FragColor = vec4(mix(vCol, uFogCol, vFog), 1.0); }\n";

    private final Context ctx;
    private final Game game;
    private int prog, aPos, aNor, aCol, uMVP, uModel, uCam, uSun, uFogNear, uFogFar, uFogCol;
    private int worldVbo, worldCount;
    private final int[] spVbo = new int[4], spCount = new int[4];
    private int w = 1, h = 1;
    private long last;
    private final float[] proj = new float[16], view = new float[16], vp = new float[16];
    private final float[] model = new float[16], mvp = new float[16];
    private final float[] eye = new float[3], fwd = new float[3];

    Renderer(Context ctx, Game game) {
        this.ctx = ctx.getApplicationContext();
        this.game = game;
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        return s;
    }

    private int upload(Mesh m) {
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0]);
        FloatBuffer fb = ByteBuffer.allocateDirect(m.n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(m.v, 0, m.n);
        fb.position(0);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.n * 4, fb, GLES20.GL_STATIC_DRAW);
        return id[0];
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        prog = GLES20.glCreateProgram();
        GLES20.glAttachShader(prog, shader(GLES20.GL_VERTEX_SHADER, VS));
        GLES20.glAttachShader(prog, shader(GLES20.GL_FRAGMENT_SHADER, FS));
        GLES20.glLinkProgram(prog);
        aPos = GLES20.glGetAttribLocation(prog, "aPos");
        aNor = GLES20.glGetAttribLocation(prog, "aNor");
        aCol = GLES20.glGetAttribLocation(prog, "aCol");
        uMVP = GLES20.glGetUniformLocation(prog, "uMVP");
        uModel = GLES20.glGetUniformLocation(prog, "uModel");
        uCam = GLES20.glGetUniformLocation(prog, "uCam");
        uSun = GLES20.glGetUniformLocation(prog, "uSun");
        uFogNear = GLES20.glGetUniformLocation(prog, "uFogNear");
        uFogFar = GLES20.glGetUniformLocation(prog, "uFogFar");
        uFogCol = GLES20.glGetUniformLocation(prog, "uFogCol");
        Mesh world = World.buildWorld();
        worldVbo = upload(world);
        worldCount = world.vertices();
        for (int i = 0; i < 4; i++) {
            Mesh m = World.species(i);
            spVbo[i] = upload(m);
            spCount[i] = m.vertices();
        }
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        last = 0;
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        w = Math.max(1, width);
        h = Math.max(1, height);
        GLES20.glViewport(0, 0, w, h);
    }

    private void draw(int vbo, int count) {
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glEnableVertexAttribArray(aNor);
        GLES20.glEnableVertexAttribArray(aCol);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 36, 0);
        GLES20.glVertexAttribPointer(aNor, 3, GLES20.GL_FLOAT, false, 36, 12);
        GLES20.glVertexAttribPointer(aCol, 3, GLES20.GL_FLOAT, false, 36, 24);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = last == 0 ? .016f : Math.min(.05f, (now - last) / 1e9f);
        last = now;
        game.update(dt);

        GLES20.glClearColor(SKY[0], SKY[1], SKY[2], 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        game.eye(eye);
        game.forward(fwd);
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], eye[0] + fwd[0], eye[1] + fwd[1], eye[2] + fwd[2], 0, 1, 0);
        Matrix.perspectiveM(proj, 0, game.fov, (float) w / h, .4f, 170f);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        GLES20.glUseProgram(prog);
        GLES20.glUniform3f(uCam, eye[0], eye[1], eye[2]);
        GLES20.glUniform3f(uSun, .42f, .80f, .32f);
        GLES20.glUniform1f(uFogNear, 45f);
        GLES20.glUniform1f(uFogFar, 140f);
        GLES20.glUniform3f(uFogCol, SKY[0], SKY[1], SKY[2]);

        Matrix.setIdentityM(model, 0);
        draw(worldVbo, worldCount);

        for (Game.Creature c : game.cs) {
            float gy = World.height(c.x, c.z);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, c.x, gy + c.bounce, c.z);
            Matrix.rotateM(model, 0, (float) Math.toDegrees(c.heading) + c.spin, 0, 1, 0);
            if (c.pose == Game.SLEEP) {
                Matrix.translateM(model, 0, 0, .25f * c.scale, 0);
                Matrix.rotateM(model, 0, 75, 0, 0, 1);
            }
            Matrix.scaleM(model, 0, c.scale, c.scale, c.scale);
            draw(spVbo[c.species], spCount[c.species]);
        }

        if (game.takeSnap()) {
            Game.Shot sh = game.shoot(vp, eye);
            final Bitmap bmp = readScreen();
            game.onShot(sh);
            final Game.Shot shot = sh;
            if (bmp != null) {
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        Album.save(ctx, bmp, shot);
                        bmp.recycle();
                    }
                }).start();
            }
        }
    }

    private Bitmap readScreen() {
        try {
            ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf);
            buf.position(0);
            Bitmap raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            raw.copyPixelsFromBuffer(buf);
            int[] px = new int[w * h], flipped = new int[w * h];
            raw.getPixels(px, 0, w, 0, 0, w, h);
            raw.recycle();
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    flipped[(h - 1 - y) * w + x] = px[y * w + x] | 0xFF000000;
            return Bitmap.createBitmap(flipped, w, h, Bitmap.Config.ARGB_8888);
        } catch (Throwable t) {
            return null;
        }
    }
}
