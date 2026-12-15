set -ex

rnd() {
  echo `od if=/dev/urandom count=1 2>/dev/null | sha256sum | cut -f1  -d' '`
}

INIT_DIR=`pwd`

# Install fonts
mkdir -p ~/.fonts
cd ~/.fonts
wget -nv -nc "https://github.com/gngrOrg/grinder/releases/download/v1.0/css-testsuite-fonts-v2.zip"
unzip -n css-testsuite-fonts-v2.zip
rm -rf AhemExtra/
fc-cache -f

cd $INIT_DIR

GRINDER_JAVA="${GRINDER_JAVA:-java}"
GRINDER_KEY="$$$(rnd)"
TEST_DIR="$HOME/grinderTest"
PROFILE_DIR="$TEST_DIR/testProfile"

MODE="${1:-harness}"
case "$MODE" in
  harness)
    TARGET="run-harness"
    ;;
  browser)
    TARGET="run"
    ;;
  *)
    echo "Usage: $0 [harness|browser]" >&2
    exit 1
    ;;
esac

ant -f src/build.xml build

mkdir -p "$TEST_DIR"
rm -f "$PROFILE_DIR/port.dat"
xvfb-run -s "-dpi 96 -screen 0 900x900x24+32" ant -f src/build.xml -Dgngr.profile="$PROFILE_DIR" -Dgngr.grinder.key="$GRINDER_KEY" $TARGET &> "$TEST_DIR/browser.log" &
GNGR_PID=$!

cd "$TEST_DIR"
GRINDER_VERSION="${GRINDER_VERSION:-1.7.1}"
if [ -z "${GRINDER_JAR:-}" ]; then
  GRINDER_JAR="$TEST_DIR/grinder-assembly-${GRINDER_VERSION}.jar"
  if [ ! -f "$GRINDER_JAR" ]; then
    wget -nv -O "$GRINDER_JAR" "https://github.com/gngrOrg/grinder/releases/download/v${GRINDER_VERSION}/grinder-assembly-${GRINDER_VERSION}.jar"
  fi
fi

if [ -n "${GRINDER_BASELINES_DIR:-}" ]; then
  BASELINES_DIR="$GRINDER_BASELINES_DIR"
else
  BASELINES_DIR="$TEST_DIR/grinderBaselines"
  if [ -d "$BASELINES_DIR" ]; then
    git -C "$BASELINES_DIR" pull
  else
    git clone --depth=1 https://github.com/UprootStaging/grinderBaselines.git "$BASELINES_DIR"
  fi
fi

ln -sfn "$BASELINES_DIR/nightly-unstable" "$TEST_DIR/nightly-unstable"
ln -sfn "$BASELINES_DIR/changeTests" "$TEST_DIR/changeTests"

cleanup() {
  if [ -n "${HTTP_SERVER_PID:-}" ] && kill -0 "$HTTP_SERVER_PID" 2>/dev/null; then
    kill "$HTTP_SERVER_PID" 2>/dev/null || true
    wait "$HTTP_SERVER_PID" 2>/dev/null || true
  fi
  if [ -n "${GNGR_PID:-}" ] && kill -0 "$GNGR_PID" 2>/dev/null; then
    kill "$GNGR_PID" 2>/dev/null || true
    wait "$GNGR_PID" 2>/dev/null || true
  fi
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

#python3 -m http.server 8000 &> /dev/null &
"$GRINDER_JAVA" -Xmx196m -jar $GRINDER_JAR serve --port=8000 &> /dev/null &
HTTP_SERVER_PID=$!

for _ in $(seq 1 60); do
  if [ -s "$PROFILE_DIR/port.dat" ]; then
    break
  fi
  if ! kill -0 "$GNGR_PID" 2>/dev/null; then
    echo "gngr exited before creating $PROFILE_DIR/port.dat" >&2
    cat "$TEST_DIR/browser.log" >&2 || true
    exit 1
  fi
  sleep 1
done

if [ ! -s "$PROFILE_DIR/port.dat" ]; then
  echo "Timed out waiting for $PROFILE_DIR/port.dat" >&2
  cat "$TEST_DIR/browser.log" >&2 || true
  exit 1
fi

CPU_CORES=$(nproc 2>/dev/null || getconf _NPROCESSORS_ONLN 2>/dev/null || echo 1)
WINDOWS=$((CPU_CORES + 1))

"$GRINDER_JAVA" -jar "$GRINDER_JAR" prepare
"$GRINDER_JAVA" -jar "$GRINDER_JAR" compare gngr --windows="$WINDOWS" "$GRINDER_KEY" --baseLine="$BASELINES_DIR/gngr" --profileDir="$PROFILE_DIR" --uploadImg=y --keepAlive ${EXTRA_GRINDER_PARAMS:-}

CHANGE_STATUS=0
"$GRINDER_JAVA" -jar "$GRINDER_JAR" checkChange gngr --windows="$WINDOWS" "$GRINDER_KEY" --profileDir="$PROFILE_DIR" --reportDir="$TEST_DIR/grinder-report/changeTests" --failOnChange ${EXTRA_CHANGE_PARAMS:-} || CHANGE_STATUS=$?
if [ "$CHANGE_STATUS" -ne 0 ]; then
  echo "checkChange exited with status $CHANGE_STATUS (informational only; not failing the run)" >&2
fi

"$GRINDER_JAVA" -jar "$GRINDER_JAR" checkBase data "$BASELINES_DIR/gngr"
