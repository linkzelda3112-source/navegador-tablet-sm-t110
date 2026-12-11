# KOF Hub

Emulador de Neo Geo para Android, nacido para **KOF 2002 Magic Plus**, con carrusel de carátulas para tus juegos.
Usa el núcleo [FinalBurn Neo](https://github.com/libretro/FBNeo) (licencia no comercial).

**No incluye juegos ni BIOS.** Usa tus propios archivos.

## Instalar
En *Releases*, descarga `KOFHub.apk` del último `kofhub-N`. Android 7+ de 64 bits.

## Archivos que necesitas (.zip, sin descomprimir)
Funciona con juegos de **Neo Geo** (KOF, Metal Slug, Samurai Shodown, Garou, etc.) en formato FinalBurn Neo,
más la BIOS `neogeo.zip`. Un clon (como Magic Plus) puede necesitar también el zip del original (`kof2002.zip`).

Toca **Agregar** y elígelos (varios a la vez). En el carrusel: toca para jugar, mantén para ver detalles,
marcar favorito, buscar carátula o poner tu propia imagen.

## Jugar
- Modo arcade: **MONEDA** y luego **START**.
- Botones A B C D y combinaciones AB, CD, ABC, BCD.
- Mando: X=A, A=B, Y=C, B=D, L1=AB, R1=CD, R2=ABC, L2=BCD, Select=moneda. Un segundo mando es el jugador 2.
- **MENÚ**: guardar y cargar (3 ranuras), imagen, tamaño de botones y volumen.

## Jugar en línea (2 jugadores)
**2 jugadores en línea** → uno toca *Crear sala* y el otro *Ver salas*.
- **A distancia:** *Abrir por internet* (contraseña opcional). Usa un servidor MQTT público de pruebas como
  relevo (EMQX, HiveMQ o Mosquitto). Con contraseña, los datos viajan cifrados con ella (sin contraseña cualquiera puede entrar); el nombre de la sala
  es visible. El servicio no tiene garantías.
- **Misma Wi-Fi:** *Abrir en mi Wi-Fi*, sin contraseña.
- Misma versión de la app y mismos archivos en los dos. En línea no hay guardado de estados.

## Ajustes
Pantalla (4:3, estirada o píxel exacto), suavizado, líneas CRT, tamaño y transparencia de botones,
botones de combos, vibración y volumen.

## Perfil y marcador
Pon tu nombre en **Perfil**. En línea se ve contra quién juegas; toca el marcador (arriba) para anotar el
resultado: el otro jugador lo confirma y se guarda en los dos teléfonos.

## Carátulas
**Detalles → Carátula**: importar un paquete .zip (imágenes con nombre MAME, p. ej. `kof2002.png`), buscar en línea, pegar un enlace https, usar una foto del teléfono y elegir el
ajuste (adaptada, rellenar o estirar).
