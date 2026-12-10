#include "host.h"
#include <android/bitmap.h>
#include <jni.h>
#include <string.h>

#define FN(r, n) JNIEXPORT r JNICALL Java_com_kofhub_Core_##n

FN(jboolean, load)(JNIEnv *e, jclass c, jstring core, jstring rom, jstring sys,
                   jstring sav, jstring mode)
{
    const char *a = (*e)->GetStringUTFChars(e, core, 0);
    const char *b = (*e)->GetStringUTFChars(e, rom, 0);
    const char *d = (*e)->GetStringUTFChars(e, sys, 0);
    const char *f = (*e)->GetStringUTFChars(e, sav, 0);
    const char *g = (*e)->GetStringUTFChars(e, mode, 0);
    int ok = host_load(a, b, d, f, g);
    (*e)->ReleaseStringUTFChars(e, core, a);
    (*e)->ReleaseStringUTFChars(e, rom, b);
    (*e)->ReleaseStringUTFChars(e, sys, d);
    (*e)->ReleaseStringUTFChars(e, sav, f);
    (*e)->ReleaseStringUTFChars(e, mode, g);
    return ok;
}

/* Ejecuta un cuadro; devuelve cuantas muestras (shorts) escribio en out. */
FN(jint, run)(JNIEnv *e, jclass c, jint p1, jint p2, jshortArray out)
{
    size_t frames;
    const int16_t *a;
    jsize cap = (*e)->GetArrayLength(e, out);
    jsize n;
    host_run((unsigned)p1, (unsigned)p2);
    a = host_audio(&frames);
    n = (jsize)(frames * 2);
    if (n > cap) n = cap;
    (*e)->SetShortArrayRegion(e, out, 0, n, a);
    return n;
}

/* (ancho << 16) | alto */
FN(jint, size)(JNIEnv *e, jclass c)
{
    unsigned w, h;
    host_frame(&w, &h);
    return (jint)((w << 16) | h);
}

FN(void, draw)(JNIEnv *e, jclass c, jobject bitmap)
{
    AndroidBitmapInfo info;
    void *pixels;
    unsigned w, h, y;
    const uint32_t *src = host_frame(&w, &h);
    if (AndroidBitmap_getInfo(e, bitmap, &info) || info.width != w || info.height != h) return;
    if (AndroidBitmap_lockPixels(e, bitmap, &pixels)) return;
    for (y = 0; y < h; y++)
        memcpy((char *)pixels + y * info.stride, src + y * w, w * 4);
    AndroidBitmap_unlockPixels(e, bitmap);
}

FN(jdouble, fps)(JNIEnv *e, jclass c)        { return host_fps(); }
FN(jdouble, sampleRate)(JNIEnv *e, jclass c) { return host_sample_rate(); }
FN(jfloat, aspect)(JNIEnv *e, jclass c)      { return host_aspect(); }
FN(void, unload)(JNIEnv *e, jclass c)        { host_unload(); }

FN(jboolean, saveState)(JNIEnv *e, jclass c, jstring path)
{
    const char *p = (*e)->GetStringUTFChars(e, path, 0);
    int ok = host_save_state(p);
    (*e)->ReleaseStringUTFChars(e, path, p);
    return ok;
}

FN(jboolean, loadState)(JNIEnv *e, jclass c, jstring path)
{
    const char *p = (*e)->GetStringUTFChars(e, path, 0);
    int ok = host_load_state(p);
    (*e)->ReleaseStringUTFChars(e, path, p);
    return ok;
}

FN(void, setNetplay)(JNIEnv *e, jclass c, jboolean on) { host_set_netplay(on); }

FN(jbyteArray, getState)(JNIEnv *e, jclass c)
{
    size_t size = host_state_size();
    jbyteArray out;
    jbyte *p;
    int ok;
    if (!size || !(out = (*e)->NewByteArray(e, (jsize)size))) return NULL;
    p = (*e)->GetByteArrayElements(e, out, 0);
    ok = host_serialize(p, size);
    (*e)->ReleaseByteArrayElements(e, out, p, 0);
    return ok ? out : NULL;
}

FN(jboolean, setState)(JNIEnv *e, jclass c, jbyteArray state)
{
    jsize size = (*e)->GetArrayLength(e, state);
    jbyte *p = (*e)->GetByteArrayElements(e, state, 0);
    int ok = host_unserialize(p, (size_t)size);
    (*e)->ReleaseByteArrayElements(e, state, p, JNI_ABORT);
    return ok;
}
