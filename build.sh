#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="$ROOT_DIR/build/classes"
DIST_DIR="$ROOT_DIR/dist"

# Artefaktname aus plugin.yml, damit das Skript fuer jedes Plugin passt.
NAME="$(sed -n 's/^name:[[:space:]]*//p' "$ROOT_DIR/src/main/resources/plugin.yml" | head -n 1 | tr -d '\r')"
if [[ -z "$NAME" ]]; then
  NAME="plugin"
fi

if [[ $# -eq 0 ]]; then
  echo "Benutzung: ./build.sh <paper-api.jar|Ordner mit JARs> [weitere JARs oder Ordner ...]"
  echo "Beispiel:  ./build.sh /pfad/zum/server/libraries"
  exit 1
fi

CP=""
add_jar() {
  if [[ -z "$CP" ]]; then
    CP="$1"
  else
    CP="$CP:$1"
  fi
}

for entry in "$@"; do
  if [[ -d "$entry" ]]; then
    # Ein Ordner wird rekursiv nach JARs durchsucht (z. B. server/libraries).
    while IFS= read -r jar; do
      add_jar "$jar"
    done < <(find "$entry" -type f -name '*.jar' | sort)
  elif [[ -f "$entry" ]]; then
    add_jar "$entry"
  else
    echo "JAR oder Ordner nicht gefunden: $entry"
    exit 1
  fi
done

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR" "$DIST_DIR"

find "$ROOT_DIR/src/main/java" -name '*.java' > "$ROOT_DIR/build/sources.txt"
javac --release 21 -cp "$CP" -d "$BUILD_DIR" @"$ROOT_DIR/build/sources.txt"

cp -R "$ROOT_DIR/src/main/resources/." "$BUILD_DIR/"
jar --create --file "$DIST_DIR/$NAME.jar" -C "$BUILD_DIR" .

echo "Gebaut: $DIST_DIR/$NAME.jar"
