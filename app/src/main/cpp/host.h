/* Anfitrion libretro minimo para el nucleo FBNeo (solo Neo Geo). */
#ifndef KOF_HOST_H
#define KOF_HOST_H
#include <stdint.h>
#include <stddef.h>

int  host_load(const char *core, const char *rom, const char *system_dir,
               const char *save_dir, const char *neo_mode);
/* Bits de p1/p2: indices RETRO_DEVICE_ID_JOYPAD_*. */
void host_run(unsigned p1, unsigned p2);
void host_unload(void);

const uint32_t *host_frame(unsigned *w, unsigned *h);   /* RGBA en memoria */
const int16_t  *host_audio(size_t *frames);             /* estereo, ultimo cuadro */
double host_fps(void);
double host_sample_rate(void);
float  host_aspect(void);

/* Modo red: el nucleo guarda estados aptos para dos aparatos. */
void   host_set_netplay(int on);
size_t host_state_size(void);
int    host_serialize(void *buf, size_t size);
int    host_unserialize(const void *buf, size_t size);

int  host_save_state(const char *path);
int  host_load_state(const char *path);
const char *host_log(void);
#endif
