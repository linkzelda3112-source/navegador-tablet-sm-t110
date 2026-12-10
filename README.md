# KOF Hub

Emulador de Neo Geo para Android, pensado para **KOF 2002 Magic Plus**.
Usa el núcleo [FinalBurn Neo](https://github.com/libretro/FBNeo) (licencia no comercial).

**No incluye juegos ni BIOS.** Usa tus propios archivos.

## Instalar
En *Releases*, descarga `KOFHub.apk` del último `kofhub-N`. Android 7+ de 64 bits.

## Archivos que necesitas (.zip, sin descomprimir)
| Archivo | Contenido |
|---|---|
| `kf2k2mp.zip` | Magic Plus (también se reconocen II, III y la variante L) |
| `kof2002.zip` | Gráficos y sonido (no hace falta si tu set es "non-merged") |
| `neogeo.zip` | BIOS de Neo Geo |

Toca **Agregar archivos** y elígelos. Se reconocen por su contenido.

## Jugar
- Modo arcade: **MONEDA** y luego **START**.
- Botones A B C D y combinaciones AB, CD, ABC, BCD.
- Mando: X=A, A=B, Y=C, B=D, L1=AB, R1=CD, R2=ABC, L2=BCD, Select=moneda. Un segundo mando es el jugador 2.
- **MENÚ**: 3 ranuras de guardado, pantalla 4:3 o estirada, filtro de imagen.

## Jugar en línea (2 jugadores)
**Jugar en línea** → el anfitrión toca *Crear partida* y el otro *Unirme* con la IP que aparece (puerto TCP 7845).
- Misma Wi-Fi o punto de acceso: funciona directo.
- A distancia: usen una VPN de red privada (Tailscale, ZeroTier) y la IP de la VPN.
- Misma versión de la app y mismos archivos en los dos. En línea no hay guardado de estados.
- No cifra ni pide contraseña: crea partida solo en redes de confianza.
