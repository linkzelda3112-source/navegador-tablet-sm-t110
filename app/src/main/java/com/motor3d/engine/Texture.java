package com.motor3d.engine;

import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLUtils;

class Texture {
    private final Bitmap bitmap;
    private int id, generation = -1;

    Texture(Bitmap b) {
        int max = Math.max(b.getWidth(), b.getHeight());
        if (max > 1024) // las GPU viejas no aguantan imágenes grandes
            b = Bitmap.createScaledBitmap(b, b.getWidth() * 1024 / max, b.getHeight() * 1024 / max, true);
        bitmap = b;
    }

    int id(int gen) {
        if (generation != gen) {
            int[] t = new int[1];
            GLES20.glGenTextures(1, t, 0);
            id = t[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0);
            generation = gen;
        }
        return id;
    }
}
