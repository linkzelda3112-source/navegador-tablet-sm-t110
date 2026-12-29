package com.motor3d.engine;

import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** OpenGL ES 2.0: luz direccional, texturas, niebla y sombras reales por mapa de sombras. */
class Renderer3D implements GLSurfaceView.Renderer {
    private static final int SHADOW_SIZE = 1024;

    private static final String VS =
        "uniform mat4 uMvp, uModel, uNormal, uLightVp; uniform vec3 uEye; uniform vec2 uFog;" +
        "attribute vec3 aPos, aNormal; attribute vec2 aUv;" +
        "varying vec3 vNormal; varying vec4 vShadow; varying vec2 vUv; varying float vFog;" +
        "void main(){ vec4 world = uModel * vec4(aPos,1.0);" +
        " vNormal = (uNormal * vec4(aNormal,0.0)).xyz; vShadow = uLightVp * world; vUv = aUv;" +
        " vFog = clamp((distance(world.xyz, uEye) - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0);" +
        " gl_Position = uMvp * vec4(aPos,1.0); }";
    private static final String PRECISION =
        "\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n";
    private static final String FS = PRECISION +
        "uniform vec3 uColor, uSky, uLight; uniform sampler2D uTex, uShadow; uniform float uShadowOn, uGlow, uAlpha; uniform vec3 uSun, uAmbient;" +
        "varying vec3 vNormal; varying vec4 vShadow; varying vec2 vUv; varying float vFog;" +
        "float lit(vec2 uv, float depth){" +
        " float near = dot(texture2D(uShadow, uv), vec4(1.0, 1.0/255.0, 1.0/65025.0, 1.0/16581375.0));" +
        " return depth > near ? 0.0 : 1.0; }" +
        "void main(){ vec4 tex = texture2D(uTex, vUv); if (tex.a < 0.5) discard;" +
        " float ndl = max(dot(normalize(vNormal), uLight), 0.0); float sun = 1.0;" +
        " vec3 p = vShadow.xyz * 0.5 + 0.5;" +
        " if (uShadowOn > 0.5 && p.x > 0.0 && p.x < 1.0 && p.y > 0.0 && p.y < 1.0 && p.z < 1.0) {" +
        "  float depth = p.z - max(0.004 * (1.0 - ndl), 0.0012); float t = 1.0 / " + SHADOW_SIZE + ".0;" +
        "  sun = (lit(p.xy, depth) + lit(p.xy + vec2(t,0.0), depth) +" +
        "         lit(p.xy + vec2(0.0,t), depth) + lit(p.xy + vec2(t,t), depth)) * 0.25; }" +
        " vec3 color = tex.rgb * uColor * mix(uAmbient + uSun * ndl * sun, vec3(1.0), uGlow);" +
        " gl_FragColor = vec4(mix(color, uSky, vFog), uAlpha); }";
    private static final String DEPTH_VS =
        "uniform mat4 uMvp; attribute vec3 aPos; void main(){ gl_Position = uMvp * vec4(aPos,1.0); }";
    private static final String DEPTH_FS = PRECISION +
        "void main(){ vec4 e = fract(gl_FragCoord.z * vec4(1.0, 255.0, 65025.0, 16581375.0));" +
        " e -= e.yzww * vec4(1.0/255.0, 1.0/255.0, 1.0/255.0, 0.0); gl_FragColor = e; }";

    private final Scene scene;
    private final Input input;
    private final Runnable afterFrame;
    private int program, depthProgram, generation, width, height;
    private int aPos, aNormal, aUv, uMvp, uModel, uNormal, uLightVp, uLight, uEye, uFog, uColor, uSky, uShadowOn, uGlow, uAlpha, uSun, uAmbient;
    private int dPos, dMvp, shadowFbo, shadowTex;
    private boolean canShadow, started;
    private Texture white;
    private final float[] proj = new float[16], view = new float[16], vp = new float[16];
    private final float[] lightProj = new float[16], lightView = new float[16], lightVp = new float[16];
    private final float[] model = new float[16], mvp = new float[16], inv = new float[16], nm = new float[16];
    private long last;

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

    private static int link(String vs, String fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs));
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs));
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException(GLES20.glGetProgramInfoLog(p));
        return p;
    }

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        generation++;
        program = link(VS, FS);
        aPos = GLES20.glGetAttribLocation(program, "aPos");
        aNormal = GLES20.glGetAttribLocation(program, "aNormal");
        aUv = GLES20.glGetAttribLocation(program, "aUv");
        uMvp = loc("uMvp"); uModel = loc("uModel"); uNormal = loc("uNormal"); uLightVp = loc("uLightVp");
        uLight = loc("uLight"); uEye = loc("uEye"); uFog = loc("uFog"); uColor = loc("uColor");
        uSky = loc("uSky"); uShadowOn = loc("uShadowOn"); uGlow = loc("uGlow"); uAlpha = loc("uAlpha"); uSun = loc("uSun"); uAmbient = loc("uAmbient");
        GLES20.glUseProgram(program);
        GLES20.glUniform1i(loc("uTex"), 0);
        GLES20.glUniform1i(loc("uShadow"), 1);
        Bitmap b = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFFFFFFFF);
        white = new Texture(b);
        createShadowMap();
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        if (!started) { scene.init(); started = true; }
        last = System.nanoTime();
    }

    /** Si el equipo no puede con las sombras, el juego sigue sin ellas. */
    private void createShadowMap() {
        canShadow = false;
        int[] range = new int[2], precision = new int[1];
        GLES20.glGetShaderPrecisionFormat(GLES20.GL_FRAGMENT_SHADER, GLES20.GL_HIGH_FLOAT, range, 0, precision, 0);
        if (precision[0] == 0) return;
        try { depthProgram = link(DEPTH_VS, DEPTH_FS); } catch (RuntimeException e) { return; }
        dPos = GLES20.glGetAttribLocation(depthProgram, "aPos");
        dMvp = GLES20.glGetUniformLocation(depthProgram, "uMvp");
        int[] id = new int[1];
        GLES20.glGenTextures(1, id, 0);
        shadowTex = id[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTex);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, SHADOW_SIZE, SHADOW_SIZE, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glGenRenderbuffers(1, id, 0);
        int depth = id[0];
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, depth);
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, SHADOW_SIZE, SHADOW_SIZE);
        GLES20.glGenFramebuffers(1, id, 0);
        shadowFbo = id[0];
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFbo);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, shadowTex, 0);
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, depth);
        canShadow = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE;
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
    }

    private int loc(String name) { return GLES20.glGetUniformLocation(program, name); }

    @Override public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = w;
        height = h;
        Matrix.perspectiveM(proj, 0, 55, w / (float) Math.max(h, 1), 0.1f, 100);
    }

    private void transform(Node n) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, n.x, n.y, n.z);
        Matrix.rotateM(model, 0, n.ry, 0, 1, 0);
        Matrix.rotateM(model, 0, n.rx, 1, 0, 0);
        Matrix.rotateM(model, 0, n.rz, 0, 0, 1);
        Matrix.scaleM(model, 0, n.sx, n.sy, n.sz);
    }

    /** Matriz de una pieza: la del objeto más el giro de la articulación. */
    private void transform(Node n, Mesh m) {
        transform(n);
        float[] a = n.poses.get(m.part);
        if (a == null) return;
        Matrix.translateM(model, 0, m.px, m.py, m.pz);
        Matrix.rotateM(model, 0, a[1], 0, 1, 0);
        Matrix.rotateM(model, 0, a[0], 1, 0, 0);
        Matrix.rotateM(model, 0, a[2], 0, 0, 1);
        Matrix.translateM(model, 0, -m.px, -m.py, -m.pz);
    }

    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = Math.min((now - last) / 1e9f, 0.05f); // evita saltos tras una pausa
        last = now;
        scene.update(dt, input);

        float l = Matrix.length(scene.lightX, scene.lightY, scene.lightZ);
        float lx = scene.lightX / l, ly = scene.lightY / l, lz = scene.lightZ / l;
        boolean shadows = canShadow && scene.shadows;
        boolean vertical = Math.abs(ly) > 0.99f;
        float a = scene.shadowArea;
        Matrix.orthoM(lightProj, 0, -a, a, -a, a, 1, 60);
        Matrix.setLookAtM(lightView, 0, scene.lookX + lx * 30, ly * 30, scene.lookZ + lz * 30,
            scene.lookX, 0, scene.lookZ, 0, vertical ? 0 : 1, vertical ? -1 : 0);
        Matrix.multiplyMM(lightVp, 0, lightProj, 0, lightView, 0);
        if (shadows) drawShadowMap();

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, width, height);
        GLES20.glClearColor(scene.skyR, scene.skyG, scene.skyB, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glUseProgram(program);
        Matrix.setLookAtM(view, 0, scene.camX, scene.camY, scene.camZ, scene.lookX, scene.lookY, scene.lookZ, 0, 1, 0);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
        GLES20.glUniform3f(uLight, lx, ly, lz);
        GLES20.glUniform3f(uEye, scene.camX, scene.camY, scene.camZ);
        GLES20.glUniform2f(uFog, scene.fogNear, scene.fogFar);
        GLES20.glUniform3f(uSky, scene.skyR, scene.skyG, scene.skyB);
        GLES20.glUniform1f(uShadowOn, shadows ? 1 : 0);
        GLES20.glUniformMatrix4fv(uLightVp, 1, false, lightVp, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadows ? shadowTex : white.id(generation));
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        enable(aPos, true); enable(aNormal, true); enable(aUv, true);

        GLES20.glUniform3f(uSun, scene.sunR, scene.sunG, scene.sunB);
        GLES20.glUniform3f(uAmbient, scene.ambientR, scene.ambientG, scene.ambientB);
        drawNodes(false);
        // efectos encima: suman luz y no tapan a los demás
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glDepthMask(false);
        GLES20.glUniform3f(uSky, 0, 0, 0);
        drawNodes(true);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        afterFrame.run();
    }

    private void drawNodes(boolean additive) {
        for (Node n : scene.nodes) {
            if (!n.visible || n.additive != additive) continue;
            GLES20.glUniform1f(uAlpha, n.alpha);
            for (Mesh m : n.parts) {
                transform(n, m);
                Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
                Matrix.invertM(inv, 0, model, 0);
                Matrix.transposeM(nm, 0, inv, 0);
                GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
                GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0);
                GLES20.glUniformMatrix4fv(uNormal, 1, false, nm, 0);
                if (m.doubleSided) GLES20.glDisable(GLES20.GL_CULL_FACE);
                else GLES20.glEnable(GLES20.GL_CULL_FACE);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, (m.texture != null ? m.texture : white).id(generation));
                GLES20.glUniform3f(uColor, n.r * m.r, n.g * m.g, n.b * m.b);
                GLES20.glUniform1f(uGlow, additive || m.glow ? 1 : 0);
                m.bind(generation, aPos, aNormal, aUv);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, m.count());
            }
        }
    }

    private void drawShadowMap() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFbo);
        GLES20.glViewport(0, 0, SHADOW_SIZE, SHADOW_SIZE);
        GLES20.glClearColor(1, 1, 1, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glUseProgram(depthProgram);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        // apagar los atributos del otro programa para que no lean memoria de más
        enable(aPos, false); enable(aNormal, false); enable(aUv, false);
        enable(dPos, true);
        for (Node n : scene.nodes) {
            if (!n.visible || n.additive) continue;
            for (Mesh m : n.parts) {
                transform(n, m);
                Matrix.multiplyMM(mvp, 0, lightVp, 0, model, 0);
                GLES20.glUniformMatrix4fv(dMvp, 1, false, mvp, 0);
                m.bind(generation, dPos, -1, -1);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, m.count());
            }
        }
        enable(dPos, false);
    }

    private static void enable(int attribute, boolean on) {
        if (attribute < 0) return;
        if (on) GLES20.glEnableVertexAttribArray(attribute);
        else GLES20.glDisableVertexAttribArray(attribute);
    }
}
