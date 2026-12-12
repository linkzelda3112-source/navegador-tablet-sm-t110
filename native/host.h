/* Anfitrion libretro minimo: carga un nucleo (.so) y le da video, audio y botones. */
#ifndef RETRO_HOST_H
#define RETRO_HOST_H
#include <stdint.h>
#include <stddef.h>

int  host_load(const char *core, const char *rom, const char *system_dir, const char *save_dir);
void host_run(unsigned pad);
void host_unload(void);
void host_reset(void);
void host_set_option(const char *key, const char *value);
void host_set_buffer(unsigned occupancy, int underrun);

const uint32_t *host_frame(unsigned *w, unsigned *h);   /* RGBA en memoria */
const int16_t  *host_audio(size_t *frames);             /* estereo, ultimo cuadro */
double host_fps(void);
double host_sample_rate(void);
float  host_aspect(void);

int  host_save_state(const char *path);
int  host_load_state(const char *path);
int  host_save_ram(const char *path);
int  host_load_ram(const char *path);
const char *host_log(void);
#endif
