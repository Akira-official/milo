#!/usr/bin/env bash
# Builds the MiloLagPanel Paper plugin against the API jars of the Paper server in rig-work/paper,
# and installs it into that server's plugins folder. Run the Paper server once first, so its libraries exist.
set -eu
cd "$(dirname "$0")"
paper=../../rig-work/paper
JDK="${JAVA_HOME_25:-/c/Program Files/Eclipse Adoptium/jdk-25.0.4.101-hotspot}"
cp=$(find "$paper/libraries" -name "*.jar" | tr '\n' ';')
rm -rf build && mkdir -p build/classes
"$JDK/bin/javac" --release 25 -nowarn -cp "$cp" -d build/classes $(find src -name "*.java")
cp resources/* build/classes/
mkdir -p "$paper/plugins"
"$JDK/bin/jar" --create --file "$paper/plugins/MiloLagPanel.jar" -C build/classes .
echo "Installed $paper/plugins/MiloLagPanel.jar"
