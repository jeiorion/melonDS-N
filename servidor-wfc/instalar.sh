#!/data/data/com.termux/files/usr/bin/bash
# Instala un servidor WiiLink WFC (https://github.com/WiiLink24/wfc-server) en Termux, para jugar por WFC
# a través de ZeroTier con melonDS LAN. Se puede ejecutar varias veces: solo hace lo que falte.
set -e

WFC_DIR="$HOME/wfc-server"
PGDATA="$PREFIX/var/lib/postgresql"
SECRETS="$HOME/.wfc-secretos"

echo "== 1/5 Instalando paquetes (Go, PostgreSQL, git) =="
pkg update -y
pkg install -y golang postgresql git openssl-tool

echo "== 2/5 Preparando la base de datos =="
if [ ! -d "$PGDATA" ]; then
    mkdir -p "$PGDATA"
    initdb "$PGDATA"
fi
if ! pg_ctl -D "$PGDATA" status > /dev/null 2>&1; then
    pg_ctl -D "$PGDATA" -l "$HOME/postgresql.log" start
    sleep 3
fi

if [ ! -f "$SECRETS" ]; then
    echo "DB_PASSWORD=$(openssl rand -hex 16)" > "$SECRETS"
    echo "API_SECRET=$(openssl rand -hex 16)" >> "$SECRETS"
    chmod 600 "$SECRETS"
fi
. "$SECRETS"

# El esquema de WiiLink asigna las tablas al usuario "wiilink"
if ! psql -d postgres -tAc "SELECT 1 FROM pg_roles WHERE rolname='wiilink'" | grep -q 1; then
    psql -d postgres -c "CREATE USER wiilink WITH PASSWORD '$DB_PASSWORD';"
fi
if ! psql -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname='wwfc'" | grep -q 1; then
    createdb -O wiilink wwfc
fi

echo "== 3/5 Descargando WiiLink WFC =="
if [ -d "$WFC_DIR/.git" ]; then
    git -C "$WFC_DIR" pull --ff-only
else
    git clone https://github.com/WiiLink24/wfc-server "$WFC_DIR"
fi

if [ ! -f "$WFC_DIR/.esquema-importado" ]; then
    PGPASSWORD="$DB_PASSWORD" psql -h 127.0.0.1 -U wiilink -d wwfc -f "$WFC_DIR/schema.sql"
    touch "$WFC_DIR/.esquema-importado"
fi

echo "== 4/5 Compilando el servidor (puede tardar varios minutos) =="
cd "$WFC_DIR"
go build

echo "== 5/5 Escribiendo la configuración =="
# Android no deja usar puertos por debajo de 1024 sin root: el servidor HTTP escucha en el 8080 y melonDS LAN
# redirige ahí las conexiones al puerto 80. Los juegos inician sesión por HTTP (melonDS LAN cambia https por
# http en memoria), así que el HTTPS queda desactivado
cat > "$WFC_DIR/config.xml" << EOF
<Config>
     <gsAddress>0.0.0.0</gsAddress>
     <nasAddress>0.0.0.0</nasAddress>
     <nasPort>8080</nasPort>
     <nasAddressHttps>127.0.0.1</nasAddressHttps>
     <nasPortHttps>8443</nasPortHttps>
     <enableHttps>false</enableHttps>
     <payloadServerAddress></payloadServerAddress>
     <frontendAddress>127.0.0.1:29998</frontendAddress>
     <frontendBackendAddress>127.0.0.1:29999</frontendBackendAddress>
     <backendAddress>127.0.0.1:29999</backendAddress>
     <backendFrontendAddress>127.0.0.1:29998</backendFrontendAddress>
     <certPath>fullchain.pem</certPath>
     <keyPath>privkey.pem</keyPath>
     <enableHttpsExploitWii>false</enableHttpsExploitWii>
     <enableHttpsExploitDS>false</enableHttpsExploitDS>
     <certDerPathWii>naswii-cert.der</certDerPathWii>
     <keyPathWii>naswii-key.pem</keyPathWii>
     <certDerPathDS>nas-cert.der</certDerPathDS>
     <wiiCertDerPathDS>nwc.der</wiiCertDerPathDS>
     <keyPathDS>nas-key.pem</keyPathDS>
     <allowDefaultDolphinKeys>true</allowDefaultDolphinKeys>
     <username>wiilink</username>
     <password>$DB_PASSWORD</password>
     <databaseAddress>127.0.0.1</databaseAddress>
     <databaseName>wwfc</databaseName>
     <logLevel>4</logLevel>
     <logOutput>StdOutAndFile</logOutput>
     <apiSecret>$API_SECRET</apiSecret>
     <eventReporting>
          <logToDatabase>true</logToDatabase>
     </eventReporting>
</Config>
EOF

echo ""
echo "Listo. Para arrancar el servidor:  bash ~/iniciar.sh"
