# melonDS N

**Versión no oficial** de [melonDS para Android](https://github.com/rafaelvcaetano/melonDS-android), el emulador de
DS y DSi. No tiene relación con los autores de [melonDS](https://melonds.kuribo64.net/) ni de su versión para
Android: todo el mérito del emulador es suyo. melonDS N solo añade algunas mejoras pensadas para celulares modestos
y para jugar en línea con un servidor propio.

melonDS N se hizo con asistencia de IA.

*Unofficial fork of melonDS for Android, not affiliated with the melonDS authors: performance options for low-end
phones and support for a self-hosted Nintendo WFC server.*

**[Descargar la última versión](https://github.com/jeiorion/melonDS-N/releases/latest)** (el archivo `.apk` de
*Assets*). Se instala aparte del melonDS oficial: puedes tener los dos.

## Qué añade

- **Rendimiento en celulares modestos**
  - *Frameskip* (salto de fotogramas) para el renderizador por software: apagado, automático o 1 a 3.
  - *Sincronización de la CPU*: precisa, rápida o muy rápida. Las rápidas sacrifican algo de precisión a cambio
    de velocidad.
  - Los hilos del emulador se fijan a los núcleos rápidos del procesador (big.LITTLE).
- **Servidor WFC propio** (*Ajustes → Sistema → Servidor WFC personalizado*): con la IP de un servidor
  [WiiLink WFC](https://github.com/WiiLink24/wfc-server) propio, el modo en línea de los juegos de DS se conecta a
  él. Pensado para [TARO.net](https://github.com/jeiorion/TARO.net), que monta ese servidor en un celular viejo y lo
  comparte con tus amigos por ZeroTier. Por dentro, el emulador:
  1. resuelve los nombres de Nintendo (`*.nintendowifi.net`) a esa IP;
  2. manda las conexiones del puerto 80 al 8080 (Android no deja usar puertos por debajo de 1024 sin root);
  3. cambia `https://` por `http://` en las direcciones de Nintendo en la memoria del juego, para no necesitar sus
     certificados. La ROM no se modifica.
- **Multijugador local por red (experimental)**: emula la conexión inalámbrica local de la DS a través de la red.
  Funciona en la misma red Wi-Fi; a larga distancia la latencia lo hace poco fiable.
- **Avisos de actualización**: la app avisa cuando hay una versión nueva en este repositorio.

melonDS N no incluye ni ayuda a conseguir juegos, BIOS ni firmware: usa los tuyos.

## Licencia y créditos

melonDS N es software libre con licencia **GPL-3.0** (ver `LICENSE`), como melonDS y melonDS para Android. Su
código completo, con todos los cambios, está en este repositorio y en
[melonDS-N-lib](https://github.com/jeiorion/melonDS-N-lib) (el núcleo del emulador).

- [melonDS](https://github.com/melonDS-emu/melonDS): Arisotura y colaboradores.
- [melonDS para Android](https://github.com/rafaelvcaetano/melonDS-android): Rafael Caetano y colaboradores.

## Para desarrolladores

### Lanzarlo desde otros frontends

Hay que tener las ROM ya escaneadas en melonDS N. Configuración:
*  Paquete: `io.github.jeiorion.melondsn`
*  Actividad: `me.magnum.melonds.ui.emulator.EmulatorActivity`
*  Parámetros (uno de estos):
    * Datos del intent (preferido): una URI de la ROM de NDS (admite ZIP y 7z), con
      [permiso de lectura concedido](https://developer.android.com/reference/android/content/Intent#FLAG_GRANT_READ_URI_PERMISSION)
    * `uri` (obsoleto): la URI [SAF](https://developer.android.com/guide/topics/providers/create-document-provider) de la ROM
    * `PATH` (obsoleto): la ruta absoluta de la ROM

Si la ROM no se había escaneado antes, el archivo de guardado no puede crearse junto a ella y va a
`Android/data/io.github.jeiorion.melondsn/files/saves`.

### Compilar

Hacen falta el SDK de Android, el NDK y CMake.

1. Clona el proyecto con sus submódulos:

   `git clone --recurse-submodules https://github.com/jeiorion/melonDS-N.git`
2. Compila con `./gradlew :app:assembleGitHubProdDebug` (Windows: `gradlew.bat :app:assembleGitHubProdDebug`).
   El APK queda en `app/build/outputs/apk/gitHubProd/debug`.

Opciones: `-PmelondsAbis=arm64-v8a` compila solo esas arquitecturas y `-PmelondsNativeJobs=2` limita las
compilaciones nativas en paralelo (para equipos con poca memoria). El tipo de compilación `optimized` es como
`release` pero firmado con la clave de depuración, para probar sin una clave propia.

Para una compilación `release` hace falta una clave propia en `local.properties`:
*  `MELONDS_KEYSTORE=<ruta del keystore>`
*  `MELONDS_KEYSTORE_PASSWORD=<contraseña del keystore>`
*  `MELONDS_KEY_ALIAS=<alias de la clave>`
*  `MELONDS_KEY_PASSWORD=<contraseña de la clave>`
