#!/usr/bin/env bash
# Сборка RPGPlugin.jar для Paper 1.21.11 (Java 21).
set -euo pipefail
cd "$(dirname "$0")"

BUILD_DIR="build/classes"
rm -rf build
mkdir -p "$BUILD_DIR"

# Paper API 1.21.11 (ищем в переменной окружения PAPER_API_JAR или в соседних папках)
PAPER_JAR="${PAPER_API_JAR:-}"
if [ -z "$PAPER_JAR" ] || [ ! -f "$PAPER_JAR" ]; then
  for cand in \
    "/tmp/mclibs/paper-api-116.jar" \
    "$(pwd)/libs/paper-api.jar" \
    "$HOME/.m2/repository/io/papermc/paper/paper-api/1.21.11-R0.1-SNAPSHOT/paper-api-1.21.11-R0.1-SNAPSHOT.jar"; do
    if [ -f "$cand" ]; then PAPER_JAR="$cand"; break; fi
  done
fi

CP_FILE="${COMPILE_CP_FILE:-/tmp/compile-cp.txt}"
if [ -n "$PAPER_JAR" ] && [ -f "$CP_FILE" ]; then
  FULL_CP="$PAPER_JAR:$(cat "$CP_FILE")"
elif [ -n "$PAPER_JAR" ]; then
  FULL_CP="$PAPER_JAR"
else
  FULL_CP="."
fi

ECJ_JAR="${ECJ_JAR:-/tmp/mclibs/ecj-3.41.0.jar}"
JAVA_BIN="java"
if [ -x "/tmp/jdk21linux/jdk4py/java-runtime/bin/java" ]; then
  JAVA_BIN="/tmp/jdk21linux/jdk4py/java-runtime/bin/java"
fi

mapfile -t SOURCES < <(find src/main/java -name '*.java' | sort)

if [ -f "$ECJ_JAR" ]; then
  echo "[build.sh] Компиляция через ECJ (-21)..."
  "$JAVA_BIN" -Dfile.encoding=UTF-8 -jar "$ECJ_JAR" -encoding UTF-8 -21 -proc:none -nowarn \
    -cp "$FULL_CP" -d "$BUILD_DIR" "${SOURCES[@]}"
elif command -v javac >/dev/null 2>&1; then
  echo "[build.sh] Компиляция через javac --release 21..."
  javac --release 21 -encoding UTF-8 -cp "$FULL_CP" -d "$BUILD_DIR" "${SOURCES[@]}"
else
  echo "[build.sh] Ошибка: не найден ни ECJ, ни javac! Укажите путь через ECJ_JAR." >&2
  exit 1
fi

cp src/main/resources/plugin.yml src/main/resources/config.yml "$BUILD_DIR/"

echo "[build.sh] Упаковка RPGPlugin.jar..."
python3 - "$BUILD_DIR" "RPGPlugin.jar" <<'PY'
import os, sys, zipfile
src, out = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
    for name in ('plugin.yml', 'config.yml'):
        z.write(os.path.join(src, name), name)
    for root, _, files in os.walk(src):
        for fn in sorted(files):
            if not fn.endswith('.class'):
                continue
            full = os.path.join(root, fn)
            rel = os.path.relpath(full, src).replace(os.sep, '/')
            z.write(full, rel)
print(f"[build.sh] Готово: {out} ({os.path.getsize(out)} байт)")
PY
