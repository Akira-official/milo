#!/usr/bin/env bash
# Starts a local test server with a web control panel, then a game client that joins it.
# Usage: bash tools/play.sh            (with Milo)
#        bash tools/play.sh vanilla    (same client without Milo, for comparison)
# Control panel: http://127.0.0.1:8765/   Server address in game: 127.0.0.1:25599
set -u
cd "$(dirname "$0")/.."
mkdir -p rig-work/server rig-work/play-client rig-work/logs
if ! grep -qs "eula=true" rig-work/server/eula.txt; then
	echo "Accept the Minecraft EULA (https://aka.ms/MinecraftEULA) for the local test server first:"
	echo "  echo eula=true > rig-work/server/eula.txt"
	exit 1
fi
cat > rig-work/server/server.properties <<'P'
online-mode=false
server-ip=127.0.0.1
server-port=25570
pause-when-empty-seconds=0
level-type=minecraft\:flat
generate-structures=false
spawn-protection=0
view-distance=8
simulation-distance=8
difficulty=peaceful
gamemode=creative
white-list=false
enforce-whitelist=false
P
log=rig-work/logs/play-server.log
./gradlew runPlayServer --console=plain > "$log" 2>&1 &
server_pid=$!
trap 'curl -s "http://127.0.0.1:8765/action?name=stop" >/dev/null 2>&1; kill $server_pid 2>/dev/null' EXIT
echo "Starting the test server..."
for _ in $(seq 180); do grep -q "RIG PANEL" "$log" && break; sleep 1; done
if ! grep -q "RIG PANEL" "$log"; then echo "The server did not start. See $log"; exit 1; fi
echo "Control panel: http://127.0.0.1:8765/"
start "" "http://127.0.0.1:8765/" 2>/dev/null || xdg-open "http://127.0.0.1:8765/" 2>/dev/null || open "http://127.0.0.1:8765/" 2>/dev/null || true
args=()
[ "${1:-}" = "vanilla" ] && args+=(-Pvanilla) && echo "Client without Milo"
./gradlew runPlayClient --console=plain "${args[@]}" > rig-work/logs/play-client.log 2>&1
echo "Client closed. Stopping the server."
