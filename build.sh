#!/usr/bin/env bash
# Compile ModeInventories with plain javac (JDK 21+) and run the pure-logic self-check.
# Usage: LIBS=/path/to/jars ./build.sh
# LIBS must contain the compile-time jars: Paper API 1.21.x and its dependencies (adventure, guava, gson,
# annotations, bungeecord-chat) plus the HuskSync Bukkit jar. Output: build/mode-inventories.jar
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"
: "${LIBS:?set LIBS to a directory containing the compile-time jars}"
classpath="$(find "$LIBS" -maxdepth 1 -name '*.jar' | paste -sd: -)"
rm -rf build/classes && mkdir -p build/classes
javac --release 21 -Xlint:all,-classfile -classpath "$classpath" -d build/classes \
    src/main/java/org/modeinventories/*.java src/test/java/org/modeinventories/*.java
java -classpath "build/classes:$classpath" org.modeinventories.ModeLogicCheck
rm -f build/classes/org/modeinventories/ModeLogicCheck.class
jar --create --file build/mode-inventories.jar -C build/classes org -C src/main/resources plugin.yml -C src/main/resources config.yml
echo "build/mode-inventories.jar"
