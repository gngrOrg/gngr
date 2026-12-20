#!/bin/bash
set -e

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_DIR"

NO_BUILD=0
ARGS=()
for arg in "$@"; do
  if [ "$arg" = "--no-build" ]; then
    NO_BUILD=1
  else
    ARGS+=("$arg")
  fi
done

if [ "$NO_BUILD" -eq 0 ]; then
  ant -q -f "$REPO_DIR/src/Render_Harness/build.xml" build
fi

CP="$REPO_DIR/src/Render_Harness/bin"
CP="$CP:$REPO_DIR/src/HTML_Renderer/bin"
CP="$CP:$REPO_DIR/src/Common/bin"
CP="$CP:$REPO_DIR/src/Platform_Public_API/bin"
CP="$CP:$REPO_DIR/src/Platform_Core/bin"
for jar in \
  "$REPO_DIR"/src/XAMJ_Build/*.jar \
  "$REPO_DIR"/src/XAMJ_Build/ext/*.jar \
  "$REPO_DIR"/src/Platform_Core/lib/*.jar; do
  if [ -f "$jar" ]; then
    CP="$CP:$jar"
  fi
done

exec xvfb-run -a -s "-dpi 96 -screen 0 900x900x24" \
  java -Dfile.encoding=utf-8 -cp "$CP" org.lobobrowser.harness.ReftestRunner "${ARGS[@]}"
