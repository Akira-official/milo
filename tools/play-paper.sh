#!/usr/bin/env bash
# Starts the Paper 26.4.1 test server in rig-work/paper (with the MiloLagPanel plugin) unless it is already
# running, opens the control panel, and starts a game client that joins through the lag proxy.
# Usage: bash tools/play-paper.sh            (with Milo)
#        bash tools/play-paper.sh vanilla    (without Milo, for comparison)
set -u
cd "$(dirname "$0")/.."
paper=rig-work/paper
JDK="${JAVA_HOME_25:-/c/Program Files/Eclipse Adoptium/jdk-25.0.4.101-hotspot}"
jar=$(ls "$paper"/paper-*.jar 2>/dev/null | head -1)
[ -n "$jar" ] || { echo "No Paper jar in $paper"; exit 1; }
grep -qs "eula=true" "$paper/eula.txt" || { echo "Accept the Minecraft EULA first: echo eula=true > $paper/eula.txt"; exit 1; }
[ -f "$paper/plugins/MiloLagPanel.jar" ] || bash tools/paper-lag/build.sh
started=0
if ! curl -s -o /dev/null http://127.0.0.1:8765/state; then
	echo "Starting Paper..."
	(cd "$paper" && "$JDK/bin/java" -Xmx2G -jar "$(basename "$jar")" --nogui > paper.log 2>&1 &)
	for _ in $(seq 120); do curl -s -o /dev/null http://127.0.0.1:8765/state && break; sleep 1; done
	started=1
fi
curl -s -o /dev/null http://127.0.0.1:8765/state || { echo "Paper did not start. See $paper/paper.log"; exit 1; }
echo "Control panel: http://127.0.0.1:8765/"
start "" "http://127.0.0.1:8765/" 2>/dev/null || xdg-open "http://127.0.0.1:8765/" 2>/dev/null || true
args=()
[ "${1:-}" = "vanilla" ] && args+=(-Pvanilla) && echo "Client without Milo"
mkdir -p rig-work/logs
./gradlew runPlayClient --console=plain "${args[@]}" > rig-work/logs/play-client.log 2>&1
if [ "$started" = 1 ]; then
	echo "Client closed. Stopping Paper."
	curl -s "http://127.0.0.1:8765/action?name=stop" > /dev/null
fi
