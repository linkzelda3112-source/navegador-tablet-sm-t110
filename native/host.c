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
    void (*get_system_info)(struct retro_system_info *);
    void (*get_system_av_info)(struct retro_system_av_info *);
    void (*run)(void);
    void (*reset)(void);
    size_t (*serialize_size)(void);
    bool (*serialize)(void *, size_t);
    bool (*unserialize)(const void *, size_t);
    bool (*load_game)(const struct retro_game_info *);
    void (*unload_game)(void);
    void *(*get_memory_data)(unsigned);
    size_t (*get_memory_size)(unsigned);
} core;

static uint32_t frame[MAX_W * MAX_H];
static unsigned frame_w = 256, frame_h = 224;
static int16_t audio[MAX_AUDIO * 2];
static size_t audio_frames;
static unsigned pad;
static enum retro_pixel_format pixfmt = RETRO_PIXEL_FORMAT_0RGB1555;
static struct retro_system_av_info av;
static char sys_dir[1024], sav_dir[1024];
static char logbuf[4096];
static int loaded;
static void *rom_buf;
static uint32_t lut[65536];
static int lut_fmt = -1;

/* Opciones del nucleo que pone la app (por ejemplo el salto de cuadros) */
static struct { char key[48]; char val[48]; } vars[24];
static int nvars;

/* Aviso de "cuanto audio hay guardado" que algunos nucleos usan para saltar cuadros solos */
static retro_audio_buffer_status_callback_t abuf_cb;
static unsigned buf_occupancy = 50;
static int buf_underrun;

static void log_add(const char *s)
{
    size_t have = strlen(logbuf), add = strlen(s);
    if (add >= sizeof(logbuf) / 2) return;
    if (have + add + 2 >= sizeof(logbuf)) {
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
        int i;
        for (i = 0; i < nvars; i++) {
            if (!strcmp(v->key, vars[i].key)) {
                v->value = vars[i].val;
                return true;
            }
        }
        v->value = NULL;
        return false;                       /* opciones por defecto del nucleo */
    }
    case RETRO_ENVIRONMENT_SET_AUDIO_BUFFER_STATUS_CALLBACK: {
        const struct retro_audio_buffer_status_callback *b = data;
        abuf_cb = b ? b->callback : NULL;
        return true;
    }
    case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
        *(bool *)data = false;
        return true;
    case RETRO_ENVIRONMENT_SET_VARIABLES:
    case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
    case RETRO_ENVIRONMENT_SET_PERFORMANCE_LEVEL:
    case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:
        return true;
    case RETRO_ENVIRONMENT_SET_MESSAGE:
        log_add(((const struct retro_message *)data)->msg);
        return true;
    default:
        return false;
    }
}

static void build_lut(void)
{
    unsigned p;
    int is565 = pixfmt == RETRO_PIXEL_FORMAT_RGB565;
    for (p = 0; p < 65536; p++) {
        unsigned r = (p >> (is565 ? 11 : 10)) & 31;
        unsigned g = is565 ? (p >> 5) & 63 : (p >> 5) & 31;
        unsigned b = p & 31;
        g = is565 ? (g << 2) | (g >> 4) : (g << 3) | (g >> 2);
        r = (r << 3) | (r >> 2);
        b = (b << 3) | (b >> 2);
        lut[p] = 0xFF000000u | (b << 16) | (g << 8) | r;
    }
    lut_fmt = (int)pixfmt;
}

static void video_refresh(const void *data, unsigned w, unsigned h, size_t pitch)
{
    unsigned x, y;
    if (!data) return;                         /* cuadro repetido */
    if (w > MAX_W) w = MAX_W;
    if (h > MAX_H) h = MAX_H;
    frame_w = w;
    frame_h = h;
    if (pixfmt != RETRO_PIXEL_FORMAT_XRGB8888 && lut_fmt != (int)pixfmt) build_lut();
    for (y = 0; y < h; y++) {
        const uint8_t *row = (const uint8_t *)data + y * pitch;
        uint32_t *out = frame + y * w;
        if (pixfmt == RETRO_PIXEL_FORMAT_XRGB8888) {
            const uint32_t *in = (const uint32_t *)row;
            for (x = 0; x < w; x++) {
                uint32_t v = in[x];
                out[x] = 0xFF000000u | ((v & 0xFF) << 16) | (v & 0xFF00) | ((v >> 16) & 0xFF);
            }
        } else {
            const uint16_t *in = (const uint16_t *)row;
            for (x = 0; x < w; x++) out[x] = lut[in[x]];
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
    int16_t s[2];
    s[0] = l;
    s[1] = r;
    audio_batch(s, 1);
}

static void input_poll(void) {}

static int16_t input_state(unsigned port, unsigned device, unsigned index, unsigned id)
{
    (void)index;
    if (port != 0 || (device & RETRO_DEVICE_MASK) != RETRO_DEVICE_JOYPAD) return 0;
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return (int16_t)pad;
    return id < 16 ? (pad >> id) & 1 : 0;
}

#define SYM(name) do { \
        *(void **)(&core.name) = dlsym(core.so, "retro_" #name); \
        if (!core.name) { log_add("Falta retro_" #name); return 0; } \
    } while (0)

int host_load(const char *path, const char *rom, const char *system_dir, const char *save_dir)
{
    struct retro_game_info info;
    struct retro_system_info si;
    logbuf[0] = 0;
    snprintf(sys_dir, sizeof(sys_dir), "%s", system_dir);
    snprintf(sav_dir, sizeof(sav_dir), "%s", save_dir);

    core.so = dlopen(path, RTLD_NOW | RTLD_LOCAL);
    if (!core.so) { log_add(dlerror()); return 0; }
    SYM(init); SYM(deinit); SYM(set_environment); SYM(set_video_refresh);
    SYM(set_audio_sample); SYM(set_audio_sample_batch); SYM(set_input_poll);
    SYM(set_input_state); SYM(get_system_info); SYM(get_system_av_info); SYM(run);
    SYM(reset); SYM(serialize_size); SYM(serialize); SYM(unserialize);
    SYM(load_game); SYM(unload_game); SYM(get_memory_data); SYM(get_memory_size);

    core.set_environment(environment);
    core.init();
    core.set_video_refresh(video_refresh);
    core.set_audio_sample(audio_sample);
    core.set_audio_sample_batch(audio_batch);
    core.set_input_poll(input_poll);
    core.set_input_state(input_state);

    memset(&si, 0, sizeof(si));
    core.get_system_info(&si);
    memset(&info, 0, sizeof(info));
    info.path = rom;
    if (!si.need_fullpath) {
        FILE *f = fopen(rom, "rb");
        long size;
        if (!f) { log_add("No se pudo leer el archivo del juego"); return 0; }
        fseek(f, 0, SEEK_END);
        size = ftell(f);
        fseek(f, 0, SEEK_SET);
        rom_buf = size > 0 ? malloc((size_t)size) : NULL;
        if (!rom_buf || fread(rom_buf, 1, (size_t)size, f) != (size_t)size) {
            fclose(f);
            log_add("No hay memoria para el juego");
            return 0;
        }
        fclose(f);
        info.data = rom_buf;
        info.size = (size_t)size;
    }
    if (!core.load_game(&info)) { log_add("El nucleo no pudo abrir este juego"); return 0; }
    core.get_system_av_info(&av);
    loaded = 1;
    return 1;
}

void host_run(unsigned p)
{
    if (!loaded) return;
    pad = p;
    audio_frames = 0;
    if (abuf_cb) abuf_cb(true, buf_occupancy, buf_underrun != 0);
    core.run();
}

void host_reset(void) { if (loaded) core.reset(); }

void host_set_option(const char *key, const char *value)
{
    int i;
    for (i = 0; i < nvars; i++) {
        if (!strcmp(vars[i].key, key)) {
            snprintf(vars[i].val, sizeof(vars[i].val), "%s", value);
            return;
        }
    }
    if (nvars < 24) {
        snprintf(vars[nvars].key, sizeof(vars[nvars].key), "%s", key);
        snprintf(vars[nvars].val, sizeof(vars[nvars].val), "%s", value);
        nvars++;
    }
}

void host_set_buffer(unsigned occupancy, int underrun)
{
    buf_occupancy = occupancy > 100 ? 100 : occupancy;
    buf_underrun = underrun;
}

void host_unload(void)
{
    if (loaded) {
        core.unload_game();
        core.deinit();
        loaded = 0;
    }
    free(rom_buf);
    rom_buf = NULL;
    abuf_cb = NULL;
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

double host_fps(void)         { return av.timing.fps > 1 ? av.timing.fps : 60.0; }
double host_sample_rate(void) { return av.timing.sample_rate > 1 ? av.timing.sample_rate : 32040; }
float  host_aspect(void)      { return av.geometry.aspect_ratio > 0 ? av.geometry.aspect_ratio : 4.0f / 3.0f; }
const char *host_log(void)    { return logbuf; }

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
    if (size > 0 && (buf = malloc((size_t)size))) {
        if (fread(buf, 1, (size_t)size, f) == (size_t)size) ok = core.unserialize(buf, (size_t)size);
        free(buf);
    }
    fclose(f);
    return ok;
}

/* Partida guardada dentro del cartucho (SRAM, flash o EEPROM) */
int host_save_ram(const char *path)
{
    size_t size;
    void *data;
    FILE *f;
    char tmp[1100];
    int ok;
    if (!loaded) return 0;
    size = core.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    data = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    if (!size || !data) return 0;
    snprintf(tmp, sizeof(tmp), "%s.tmp", path);
    if (!(f = fopen(tmp, "wb"))) return 0;
    ok = fwrite(data, 1, size, f) == size;
    ok = (fclose(f) == 0) && ok;
    if (ok) ok = rename(tmp, path) == 0;
    return ok;
}

int host_load_ram(const char *path)
{
    size_t size, got;
    void *data;
    FILE *f;
    if (!loaded) return 0;
    size = core.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    data = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    if (!size || !data || !(f = fopen(path, "rb"))) return 0;
    got = fread(data, 1, size, f);
    fclose(f);
    return got > 0;
}
