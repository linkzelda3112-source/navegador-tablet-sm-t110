package com.cubimundo;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** OpenGL ES 2.0. Si no hay partida, muestra el avatar girando. */
final class Renderer implements GLSurfaceView.Renderer, Scene.Painter {
    interface Listener { void onFrame(int events); }

    private static final String VS =
            "uniform mat4 uMvp; uniform vec3 uTint; uniform vec3 uSky;\n"
            + "attribute vec3 aPos; attribute vec3 aCol; varying lowp vec3 vCol;\n"
            + "void main(){ gl_Position = uMvp * vec4(aPos,1.0);\n"
            + " float fog = clamp((gl_Position.w - 30.0) / 70.0, 0.0, 1.0);\n"
            + " vCol = mix(aCol * uTint, uSky, fog); }";
    private static final String FS =
            "precision mediump float; varying lowp vec3 vCol;\n"
            + "void main(){ gl_FragColor = vec4(vCol,1.0); }";

    private final Game game;
    private final Input input;
    private final Listener listener;
    private final Camera cam = new Camera();
    private final Geo geo = new Geo();
    private final float[] model = new float[16], mvp = new float[16];
    private final int[] vbo = new int[3];       // fijo, bloques, cubo unidad
    private final int[] count = new int[3];
    private int aPos, aCol, uMvp, uTint, uSky;
    private float aspect = 1.6f, camY, spin;
    private long last;
    private int placed, removed;
    Game.Body preview;

    Renderer(Game game, Input input, Listener listener) {
        this.game = game;
        this.input = input;
        this.listener = listener;
        if (game != null) camY = game.me.y;
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        int prog = GLES20.glCreateProgram();
        GLES20.glAttachShader(prog, shader(GLES20.GL_VERTEX_SHADER, VS));
        GLES20.glAttachShader(prog, shader(GLES20.GL_FRAGMENT_SHADER, FS));
        GLES20.glLinkProgram(prog);
        GLES20.glUseProgram(prog);
        aPos = GLES20.glGetAttribLocation(prog, "aPos");
        aCol = GLES20.glGetAttribLocation(prog, "aCol");
        uMvp = GLES20.glGetUniformLocation(prog, "uMvp");
        uTint = GLES20.glGetUniformLocation(prog, "uTint");
        uSky = GLES20.glGetUniformLocation(prog, "uSky");
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glEnableVertexAttribArray(aCol);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glGenBuffers(3, vbo, 0);
        geo.clear();
        geo.box(-0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0xFFFFFF);
        upload(2);
        if (game != null) {
            Scene.staticWorld(game.world, geo);
            upload(0);
            game.voxelsDirty = true;
        }
        last = System.nanoTime();
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        return s;
    }

    private void upload(int i) {
        count[i] = geo.vertices();
        FloatBuffer b = ByteBuffer.allocateDirect(Math.max(4, geo.n * 4))
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(geo.v, 0, geo.n).position(0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo[i]);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, geo.n * 4, b, GLES20.GL_STATIC_DRAW);
    }

    private void bind(int i) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo[i]);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 24, 0);
        GLES20.glVertexAttribPointer(aCol, 3, GLES20.GL_FLOAT, false, 24, 12);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        GLES20.glViewport(0, 0, w, h);
        aspect = w / (float) h;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        int events = 0;
        int sky = 0x1E2A44;
        if (game != null) {
            sky = game.world.sky;
            events = simulate(dt);
            float tx = game.me.x, tz = game.me.z;
            float ty = Math.max(game.me.y, game.world.killY + 3);
            camY += (ty - camY) * Math.min(1, dt * 8);
            cam.yaw = input.camYaw;
            cam.pitch = input.camPitch;
            cam.update(tx, camY + 1.6f, tz, aspect);
        } else {
            spin += dt;
            cam.yaw = (float) Math.PI;
            cam.pitch = 0.15f;
            cam.dist = 4.6f;
            cam.update(0, 1.2f, 0, aspect);
        }
        float r = ((sky >> 16) & 255) / 255f, g = ((sky >> 8) & 255) / 255f, b = (sky & 255) / 255f;
        GLES20.glClearColor(r, g, b, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glUniform3f(uSky, r, g, b);
        if (game != null) {
            if (game.voxelsDirty) {
                game.voxelsDirty = false;
                Scene.voxels(game.world, geo);
                upload(1);
            }
            GLES20.glUniformMatrix4fv(uMvp, 1, false, cam.vp, 0);
            GLES20.glUniform3f(uTint, 1, 1, 1);
            for (int i = 0; i < 2; i++) {
                if (count[i] == 0) continue;
                bind(i);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count[i]);
            }
        }
        bind(2);
        if (game != null) {
            Scene.dynamic(game, this);
        } else if (preview != null) {
            preview.yaw = spin * 0.8f;
            Scene.avatar(preview, this);
        }
        if (listener != null) listener.onFrame(events);
    }

    private int simulate(float dt) {
        float yaw = input.camYaw;
        float s = (float) Math.sin(yaw), c = (float) Math.cos(yaw);
        float fx = input.stickX, fy = input.stickY;
        float mx = s * fy - c * fx, mz = c * fy + s * fx;
        boolean jump = input.jumpHeld || input.jumpTap;
        input.jumpTap = false;
        int steps = Math.max(1, (int) Math.ceil(dt * 60));
        for (int i = 0; i < steps; i++) game.step(dt / steps, mx, mz, jump);
        if (input.place != placed) {
            placed = input.place;
            game.place(input.color);
        }
        if (input.remove != removed) {
            removed = input.remove;
            game.remove();
        }
        int e = game.events;
        game.events = 0;
        return e;
    }

    @Override
    public void cube(float x, float y, float z, float sx, float sy, float sz, float yaw, int rgb) {
        float s = (float) Math.sin(yaw), c = (float) Math.cos(yaw);
        model[0] = c * sx;  model[1] = 0;  model[2] = -s * sx; model[3] = 0;
        model[4] = 0;       model[5] = sy; model[6] = 0;       model[7] = 0;
        model[8] = s * sz;  model[9] = 0;  model[10] = c * sz; model[11] = 0;
        model[12] = x;      model[13] = y; model[14] = z;      model[15] = 1;
        M4.mul(mvp, cam.vp, model);
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
        GLES20.glUniform3f(uTint, ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count[2]);
    }
}
