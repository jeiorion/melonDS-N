# Servidor WFC propio para melonDS LAN

Permite jugar en línea (Nintendo WFC) con melonDS LAN usando un servidor
[WiiLink WFC](https://github.com/WiiLink24/wfc-server) propio, alojado en un móvil Android con Termux
y accesible a través de ZeroTier.

## Cómo funciona

melonDS LAN tiene el ajuste **Ajustes → Sistema → Servidor WFC personalizado (IP)**. Con una IP puesta:

1. Los nombres de los servidores de Nintendo (`*.nintendowifi.net`) se resuelven a esa IP.
2. Las conexiones HTTP (puerto 80) a ese servidor se redirigen al puerto 8080, porque Android no
   permite usar puertos por debajo de 1024 sin root.
3. En la memoria del juego, `https://` se cambia por `http://` en las direcciones de Nintendo, para no
   necesitar los certificados de Nintendo. La ROM no se modifica.

Solo funciona con el emulador: una DS o 3DS real no aplica estos cambios.

## Instalación (en el móvil servidor)

1. Instala [Termux](https://github.com/termux/termux-app/releases) (versión de GitHub) y ZeroTier.
   Únete a tu red de ZeroTier.
2. Copia `instalar.sh` e `iniciar.sh` a la carpeta de inicio de Termux y ejecuta:
   ```
   bash instalar.sh
   ```
   Instala Go y PostgreSQL, crea la base de datos y compila el servidor. Hay que ejecutarlo
   **dentro de la app de Termux**: lanzado desde fuera (por ejemplo con `adb run-as`), PostgreSQL se
   queda colgado al crear la base de datos.
3. Arranca el servidor con `bash iniciar.sh` y déjalo abierto. Ciérralo con Ctrl+C.

## Botones en la pantalla de inicio (opcional)

Con [Termux:Widget](https://github.com/termux/termux-widget/releases) (versión de GitHub, tiene que
coincidir con la de Termux), copia los archivos de `atajos/` a `~/.shortcuts/` con permisos de
ejecución (`chmod 700 ~/.shortcuts/*`) y añade el widget a la pantalla de inicio.

## En los teléfonos que juegan

1. Conéctate a la misma red de ZeroTier.
2. En melonDS LAN, pon la IP de ZeroTier **del móvil servidor** en *Servidor WFC personalizado*.
3. Entra en el modo Nintendo WFC del juego.
