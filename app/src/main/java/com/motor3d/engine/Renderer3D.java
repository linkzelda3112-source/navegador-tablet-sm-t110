package com.motor3d.engine;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** OpenGL ES 2.0: una luz direccional, luz ambiente y niebla. */
class Renderer3D implements GLSurfaceView.Renderer {
    private static final String VS =
        "uniform mat4 uMvp, uModel, uNormal; attribute vec3 aPos, aNormal;" +
        "uniform vec3 uLight, uEye; uniform vec2 uFog; varying float vShade, vFog;" +
        "void main(){ vec3 n = normalize((uNormal * vec4(aNormal,0.0)).xyz);" +
        " vShade = 0.35 + 0.65 * max(dot(n, uLight), 0.0);" +
        " float d = distance((uModel * vec4(aPos,1.0)).xyz, uEye);" +
        " vFog = clamp((d - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0);" +
        " gl_Position = uMvp * vec4(aPos,1.0); }";
    private static final String FS =
        "precision mediump float; uniform vec3 uColor, uSky; varying float vShade, vFog;" +
        "void main(){ gl_FragColor = vec4(mix(uColor * vShade, uSky, vFog), 1.0); }";

    private final Scene scene;
    private final Input input;
    private final Runnable afterFrame;
    private int program, generation;
    private int aPos, aNormal, uMvp, uModel, uNormal, uLight, uEye, uFog, uColor, uSky;
    private final float[] proj = new float[16], view = new float[16], vp = new float[16];
    private final float[] model = new float[16], mvp = new float[16], inv = new float[16], nm = new float[16];
    private long last;
    private boolean started;

    Renderer3D(Scene scene, Input input, Runnable afterFrame) {
        this.scene = scene;
        this.input = input;
        this.afterFrame = afterFrame;
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException(GLES20.glGetShaderInfoLog(s));
        return s;
    }

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        generation++;
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VS));
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, FS));
        GLES20.glLinkProgram(program);
        aPos = GLES20.glGetAttribLocation(program, "aPos");
        aNormal = GLES20.glGetAttribLocation(program, "aNormal");
        uMvp = loc("uMvp"); uModel = loc("uModel"); uNormal = loc("uNormal"); uLight = loc("uLight");
        uEye = loc("uEye"); uFog = loc("uFog"); uColor = loc("uColor"); uSky = loc("uSky");
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_CULL_FACE);
        if (!started) { scene.init(); started = true; }
        last = System.nanoTime();
    }

    private int loc(String name) { return GLES20.glGetUniformLocation(program, name); }

    @Override public void onSurfaceChanged(GL10 gl, int w, int h) {
        GLES20.glViewport(0, 0, w, h);
        Matrix.perspectiveM(proj, 0, 55, w / (float) Math.max(h, 1), 0.1f, 100);
    }

    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = Math.min((now - last) / 1e9f, 0.05f); // evita saltos tras una pausa
        last = now;
        scene.update(dt, input);

        GLES20.glClearColor(scene.skyR, scene.skyG, scene.skyB, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glUseProgram(program);
        Matrix.setLookAtM(view, 0, scene.camX, scene.camY, scene.camZ, scene.lookX, scene.lookY, scene.lookZ, 0, 1, 0);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
        float l = Matrix.length(scene.lightX, scene.lightY, scene.lightZ);
        GLES20.glUniform3f(uLight, scene.lightX / l, scene.lightY / l, scene.lightZ / l);
        GLES20.glUniform3f(uEye, scene.camX, scene.camY, scene.camZ);
        GLES20.glUniform2f(uFog, scene.fogNear, scene.fogFar);
        GLES20.glUniform3f(uSky, scene.skyR, scene.skyG, scene.skyB);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glEnableVertexAttribArray(aNormal);

        for (Node n : scene.nodes) {
            if (!n.visible) continue;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, n.x, n.y, n.z);
            Matrix.rotateM(model, 0, n.ry, 0, 1, 0);
            Matrix.rotateM(model, 0, n.rx, 1, 0, 0);
            Matrix.rotateM(model, 0, n.rz, 0, 0, 1);
            Matrix.scaleM(model, 0, n.sx, n.sy, n.sz);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            Matrix.invertM(inv, 0, model, 0);
            Matrix.transposeM(nm, 0, inv, 0);
            GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
            GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0);
            GLES20.glUniformMatrix4fv(uNormal, 1, false, nm, 0);
            GLES20.glUniform3f(uColor, n.r, n.g, n.b);
            n.mesh.bind(generation, aPos, aNormal);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, n.mesh.count());
        }
        afterFrame.run();
    }
}
