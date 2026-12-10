#include "host.h"
#include "libretro.h"
#include <dlfcn.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define MAX_W 640
#define MAX_H 480
#define MAX_AUDIO 8192

static struct {
    void *so;
    void (*init)(void);
    void (*deinit)(void);
    void (*set_environment)(retro_environment_t);
    void (*set_video_refresh)(retro_video_refresh_t);
    void (*set_audio_sample)(retro_audio_sample_t);
    void (*set_audio_sample_batch)(retro_audio_sample_batch_t);
    void (*set_input_poll)(retro_input_poll_t);
    void (*set_input_state)(retro_input_state_t);
    void (*get_system_av_info)(struct retro_system_av_info *);
    void (*run)(void);
    size_t (*serialize_size)(void);
    bool (*serialize)(void *, size_t);
    bool (*unserialize)(const void *, size_t);
    bool (*load_game)(const struct retro_game_info *);
    void (*unload_game)(void);
} core;

static uint32_t frame[MAX_W * MAX_H];
static unsigned frame_w = 320, frame_h = 224;
static int16_t audio[MAX_AUDIO * 2];
static size_t audio_frames;
static unsigned pad[2];
static enum retro_pixel_format pixfmt = RETRO_PIXEL_FORMAT_0RGB1555;
static struct retro_system_av_info av;
static char sys_dir[1024], sav_dir[1024], mode[32];
static char logbuf[4096];
static int loaded;
static int netplay;

static void log_add(const char *s)
{
    size_t have = strlen(logbuf), add = strlen(s);
    if (add >= sizeof(logbuf) / 2) return;
    if (have + add + 2 >= sizeof(logbuf)) {   /* conserva lo mas reciente */
        memmove(logbuf, logbuf + have / 2, have - have / 2 + 1);
        have = strlen(logbuf);
    }
    memcpy(logbuf + have, s, add + 1);
    if (add && s[add - 1] != '\n') strcat(logbuf, "\n");
}

static void core_log(enum retro_log_level level, const char *fmt, ...)
{
    char line[512];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(line, sizeof(line), fmt, ap);
    va_end(ap);
    if (level >= RETRO_LOG_WARN) log_add(line);
}

static bool environment(unsigned cmd, void *data)
{
    switch (cmd) {
    case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
        ((struct retro_log_callback *)data)->log = core_log;
        return true;
    case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
        *(const char **)data = sys_dir;
        return true;
    case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
        *(const char **)data = sav_dir;
        return true;
    case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
        pixfmt = *(const enum retro_pixel_format *)data;
        return true;
    case RETRO_ENVIRONMENT_GET_CAN_DUPE:
        *(bool *)data = true;
        return true;
    case RETRO_ENVIRONMENT_SET_GEOMETRY:
        av.geometry = *(const struct retro_game_geometry *)data;
        return true;
    case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO:
        av = *(const struct retro_system_av_info *)data;
        return true;
    case RETRO_ENVIRONMENT_GET_VARIABLE: {
        struct retro_variable *v = data;
        v->value = NULL;
        if (!strcmp(v->key, "fbneo-neogeo-mode")) v->value = mode;
        else if (!strcmp(v->key, "fbneo-samplerate")) v->value = "48000";
        return v->value != NULL;
    }
    case RETRO_ENVIRONMENT_GET_SAVESTATE_CONTEXT:
        if (data)
            *(int *)data = netplay ? RETRO_SAVESTATE_CONTEXT_ROLLBACK_NETPLAY
                                   : RETRO_SAVESTATE_CONTEXT_NORMAL;
        return true;
    case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
        *(bool *)data = false;
        return true;
    case RETRO_ENVIRONMENT_SET_MESSAGE:
        log_add(((const struct retro_message *)data)->msg);
        return true;
    default:
        return false;
    }
}

static uint32_t rgba(unsigned r, unsigned g, unsigned b)
{
    return 0xFF000000u | (b << 16) | (g << 8) | r;
}

static void video_refresh(const void *data, unsigned w, unsigned h, size_t pitch)
{
    unsigned x, y;
    if (!data) return;                         /* cuadro repetido */
    if (w > MAX_W) w = MAX_W;
    if (h > MAX_H) h = MAX_H;
    frame_w = w;
    frame_h = h;
    for (y = 0; y < h; y++) {
        const uint8_t *row = (const uint8_t *)data + y * pitch;
        uint32_t *out = frame + y * w;
        if (pixfmt == RETRO_PIXEL_FORMAT_XRGB8888) {
            const uint32_t *in = (const uint32_t *)row;
            for (x = 0; x < w; x++)
                out[x] = rgba((in[x] >> 16) & 255, (in[x] >> 8) & 255, in[x] & 255);
        } else {
            const uint16_t *in = (const uint16_t *)row;
            int is565 = pixfmt == RETRO_PIXEL_FORMAT_RGB565;
            for (x = 0; x < w; x++) {
                unsigned p = in[x];
                unsigned r = (p >> (is565 ? 11 : 10)) & 31;
                unsigned g = is565 ? (p >> 5) & 63 : (p >> 5) & 31;
                unsigned b = p & 31;
                g = is565 ? (g << 2) | (g >> 4) : (g << 3) | (g >> 2);
                out[x] = rgba((r << 3) | (r >> 2), g, (b << 3) | (b >> 2));
            }
        }
    }
}

static size_t audio_batch(const int16_t *data, size_t frames)
{
    size_t room = MAX_AUDIO - audio_frames;
    size_t n = frames < room ? frames : room;
    memcpy(audio + audio_frames * 2, data, n * 2 * sizeof(int16_t));
    audio_frames += n;
    return frames;
}

static void audio_sample(int16_t l, int16_t r)
{
    int16_t s[2] = { l, r };
    audio_batch(s, 1);
}

static void input_poll(void) {}

static int16_t input_state(unsigned port, unsigned device, unsigned index, unsigned id)
{
    (void)index;
    if (port > 1 || (device & RETRO_DEVICE_MASK) != RETRO_DEVICE_JOYPAD) return 0;
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return (int16_t)pad[port];
    return id < 16 ? (pad[port] >> id) & 1 : 0;
}

#define SYM(name) do { \
        *(void **)(&core.name) = dlsym(core.so, "retro_" #name); \
        if (!core.name) { log_add("Falta retro_" #name); return 0; } \
    } while (0)

int host_load(const char *path, const char *rom, const char *system_dir,
              const char *save_dir, const char *neo_mode)
{
    struct retro_game_info info;
    logbuf[0] = 0;
    snprintf(sys_dir, sizeof(sys_dir), "%s", system_dir);
    snprintf(sav_dir, sizeof(sav_dir), "%s", save_dir);
    snprintf(mode, sizeof(mode), "%s", neo_mode);

    core.so = dlopen(path, RTLD_NOW | RTLD_LOCAL);
    if (!core.so) { log_add(dlerror()); return 0; }
    SYM(init); SYM(deinit); SYM(set_environment); SYM(set_video_refresh);
    SYM(set_audio_sample); SYM(set_audio_sample_batch); SYM(set_input_poll);
    SYM(set_input_state); SYM(get_system_av_info); SYM(run); SYM(serialize_size);
    SYM(serialize); SYM(unserialize); SYM(load_game); SYM(unload_game);

    core.set_environment(environment);
    core.init();
    core.set_video_refresh(video_refresh);
    core.set_audio_sample(audio_sample);
    core.set_audio_sample_batch(audio_batch);
    core.set_input_poll(input_poll);
    core.set_input_state(input_state);

    memset(&info, 0, sizeof(info));
    info.path = rom;
    if (!core.load_game(&info)) return 0;
    core.get_system_av_info(&av);
    loaded = 1;
    return 1;
}

void host_run(unsigned p1, unsigned p2)
{
    if (!loaded) return;
    pad[0] = p1;
    pad[1] = p2;
    audio_frames = 0;
    core.run();
}

void host_unload(void)
{
    if (loaded) {
        core.unload_game();                    /* aqui FBNeo guarda su NVRAM */
        core.deinit();
        loaded = 0;
    }
}

const uint32_t *host_frame(unsigned *w, unsigned *h)
{
    *w = frame_w;
    *h = frame_h;
    return frame;
}

const int16_t *host_audio(size_t *frames)
{
    *frames = audio_frames;
    return audio;
}

double host_fps(void)         { return av.timing.fps > 1 ? av.timing.fps : 59.185606; }
double host_sample_rate(void) { return av.timing.sample_rate > 1 ? av.timing.sample_rate : 48000; }
float  host_aspect(void)      { return av.geometry.aspect_ratio > 0 ? av.geometry.aspect_ratio : 4.0f / 3.0f; }
const char *host_log(void)    { return logbuf; }

void host_set_netplay(int on) { netplay = on; }

size_t host_state_size(void) { return loaded ? core.serialize_size() : 0; }

int host_serialize(void *buf, size_t size)
{
    return loaded && core.serialize(buf, size);
}

int host_unserialize(const void *buf, size_t size)
{
    return loaded && core.unserialize(buf, size);
}

int host_save_state(const char *path)
{
    size_t size;
    void *buf;
    FILE *f;
    char tmp[1100];
    int ok;
    if (!loaded || !(size = core.serialize_size())) return 0;
    if (!(buf = malloc(size))) return 0;
    ok = core.serialize(buf, size);
    snprintf(tmp, sizeof(tmp), "%s.tmp", path);
    if (ok && (f = fopen(tmp, "wb"))) {
        ok = fwrite(buf, 1, size, f) == size;
        ok = (fclose(f) == 0) && ok;
        if (ok) ok = rename(tmp, path) == 0;
    } else {
        ok = 0;
    }
    free(buf);
    return ok;
}

int host_load_state(const char *path)
{
    FILE *f;
    long size;
    void *buf;
    int ok = 0;
    if (!loaded || !(f = fopen(path, "rb"))) return 0;
    fseek(f, 0, SEEK_END);
    size = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (size > 0 && (buf = malloc(size))) {
        if (fread(buf, 1, size, f) == (size_t)size) ok = core.unserialize(buf, size);
        free(buf);
    }
    fclose(f);
    return ok;
}
