#include "host.h"
#include <android/bitmap.h>
#include <jni.h>
#include <string.h>

#define FN(r, n) JNIEXPORT r JNICALL Java_com_retrohub_Core_##n

FN(jboolean, load)(JNIEnv *e, jclass c, jstring core, jstring rom, jstring sys, jstring sav)
{
    const char *a = (*e)->GetStringUTFChars(e, core, 0);
    const char *b = (*e)->GetStringUTFChars(e, rom, 0);
    const char *d = (*e)->GetStringUTFChars(e, sys, 0);
    const char *f = (*e)->GetStringUTFChars(e, sav, 0);
    int ok = host_load(a, b, d, f);
    (*e)->ReleaseStringUTFChars(e, core, a);
    (*e)->ReleaseStringUTFChars(e, rom, b);
    (*e)->ReleaseStringUTFChars(e, sys, d);
    (*e)->ReleaseStringUTFChars(e, sav, f);
    return ok;
}

/* Ejecuta un cuadro; devuelve cuantas muestras (shorts) escribio en out. */
FN(jint, run)(JNIEnv *e, jclass c, jint pad, jshortArray out)
{
    size_t frames;
    const int16_t *a;
    jsize cap = (*e)->GetArrayLength(e, out);
    jsize n;
    host_run((unsigned)pad);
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
FN(void, reset)(JNIEnv *e, jclass c)         { host_reset(); }
FN(void, option)(JNIEnv *e, jclass c, jstring key, jstring value)
{
    const char *k = (*e)->GetStringUTFChars(e, key, 0);
    const char *v = (*e)->GetStringUTFChars(e, value, 0);
    host_set_option(k, v);
    (*e)->ReleaseStringUTFChars(e, key, k);
    (*e)->ReleaseStringUTFChars(e, value, v);
}

FN(void, buffer)(JNIEnv *e, jclass c, jint occupancy, jboolean underrun)
{
    host_set_buffer(occupancy < 0 ? 0 : (unsigned)occupancy, underrun ? 1 : 0);
}

FN(jstring, log)(JNIEnv *e, jclass c)        { return (*e)->NewStringUTF(e, host_log()); }

#define PATH_FN(name, call) \
    FN(jboolean, name)(JNIEnv *e, jclass c, jstring path) \
    { \
        const char *p = (*e)->GetStringUTFChars(e, path, 0); \
        int ok = call(p); \
        (*e)->ReleaseStringUTFChars(e, path, p); \
        return ok; \
    }

PATH_FN(saveState, host_save_state)
PATH_FN(loadState, host_load_state)
PATH_FN(saveRam, host_save_ram)
PATH_FN(loadRam, host_load_ram)
