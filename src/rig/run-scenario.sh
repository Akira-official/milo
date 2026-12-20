#!/usr/bin/env bash
# Runs the lag scenario once. Usage: src/rig/run-scenario.sh <label> [extra gradle args, e.g. -Pbaseline]
# Needs rig-work/server/eula.txt with eula=true (https://aka.ms/MinecraftEULA).
set -u
cd "$(dirname "$0")/../.."
label=$1; shift
logs=rig-work/logs; mkdir -p "$logs" rig-work/server rig-work/client
rm -rf rig-work/server/world
cat > rig-work/server/server.properties <<'P'
online-mode=false
server-ip=127.0.0.1
server-port=25570
pause-when-empty-seconds=0
level-type=minecraft\:flat
generate-structures=false
spawn-protection=0
view-distance=6
simulation-distance=6
difficulty=peaceful
gamemode=creative
white-list=false
enforce-whitelist=false
network-compression-threshold=-1
P
./gradlew runRigServer --console=plain > "$logs/$label-server.log" 2>&1 &
for _ in $(seq 120); do grep -q "RIG READY" "$logs/$label-server.log" && break; sleep 1; done
grep -q "RIG READY" "$logs/$label-server.log" || { echo "server did not start"; tail -20 "$logs/$label-server.log"; exit 1; }
./gradlew runRigClient --console=plain -Plabel="$label" "$@" > "$logs/$label-client.log" 2>&1
echo "client exit $?"
wait
mkdir -p "rig-work/client/results/$label"
cp rig-work/server/packets.txt "rig-work/client/results/$label/" 2>/dev/null
ls "rig-work/client/results/$label"
