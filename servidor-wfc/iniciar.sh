#!/data/data/com.termux/files/usr/bin/bash
# Arranca el servidor WiiLink WFC instalado con instalar.sh. Ciérralo con Ctrl+C.

PGDATA="$PREFIX/var/lib/postgresql"

# Evita que Android duerma Termux mientras el servidor está encendido
termux-wake-lock 2> /dev/null || true

if ! pg_ctl -D "$PGDATA" status > /dev/null 2>&1; then
    pg_ctl -D "$PGDATA" -l "$HOME/postgresql.log" start
    sleep 3
fi

echo "Pon la IP de ZeroTier de este teléfono (se ve en la app de ZeroTier) en:"
echo "  melonDS LAN → Ajustes → Sistema → Servidor WFC personalizado"
echo ""

cd "$HOME/wfc-server"
./wwfc
