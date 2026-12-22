#!/usr/bin/env bash
# Сборка RPGPlugin.jar для Paper 1.21.11 (Java 21) без Maven (альтернатива `mvn package`).
# Переменные окружения (необязательно):
#   PAPER_API_JAR   — путь к paper-api-1.21.11.jar
#   COMPILE_CP_FILE — файл со списком jar через ':' (класспас компиляции)
#   ECJ_JAR         — путь к ecj.jar (если javac недоступен)
#   JAVA_BIN        — исполняемый java
set -euo pipefail
cd "$(dirname "$0")"

BUILD_DIR="build/classes"
rm -rf build
mkdir -p "$BUILD_DIR"

# Paper API 1.21.11
PAPER_JAR="${PAPER_API_JAR:-}"
if [ -z "$PAPER_JAR" ] || [ ! -f "$PAPER_JAR" ]; then
  for cand in \
    "$(pwd)/libs/paper-api.jar" \
    "$(pwd)/.tools/libs/paper-api-1.21.11.jar" \
    "$HOME/.m2/repository/io/papermc/paper/paper-api/1.21.11-R0.1-SNAPSHOT/paper-api-1.21.11-R0.1-SNAPSHOT.jar" \
    "/tmp/cp-libs/00-paper-api.jar" \
    "/tmp/mclibs/paper-api-116.jar"; do
    if [ -f "$cand" ]; then PAPER_JAR="$cand"; break; fi
  done
fi

CP_FILE="${COMPILE_CP_FILE:-}"
if [ -z "$CP_FILE" ] || [ ! -f "$CP_FILE" ]; then
  for cand in "/tmp/compile-cp.txt" "$(pwd)/.tools/cp.txt" "/tmp/cp.txt"; do
    if [ -f "$cand" ]; then CP_FILE="$cand"; break; fi
  done
fi

FULL_CP="$PAPER_JAR"
if [ -n "$CP_FILE" ] && [ -f "$CP_FILE" ]; then
  if [ -n "$FULL_CP" ]; then FULL_CP="$FULL_CP:$(cat "$CP_FILE")"; else FULL_CP="$(cat "$CP_FILE")"; fi
fi
if [ -n "${CLASSPATH:-}" ]; then
  if [ -n "$FULL_CP" ]; then FULL_CP="$FULL_CP:$CLASSPATH"; else FULL_CP="$CLASSPATH"; fi
fi
if [ -z "$FULL_CP" ]; then FULL_CP="."; fi

ECJ_JAR="${ECJ_JAR:-}"
if [ -z "$ECJ_JAR" ] || [ ! -f "$ECJ_JAR" ]; then
  for cand in "$(pwd)/.tools/ecj.jar" "/tmp/ecjhome/ecj.jar" "/tmp/mclibs/ecj-3.41.0.jar"; do
    if [ -f "$cand" ]; then ECJ_JAR="$cand"; break; fi
  done
fi

if [ -z "${JAVA_BIN:-}" ] || [ ! -x "$JAVA_BIN" ]; then
  if [ -x "/tmp/jdk21linux/jdk4py/java-runtime/bin/java" ]; then
    JAVA_BIN="/tmp/jdk21linux/jdk4py/java-runtime/bin/java"
  elif [ -x "/tmp/jdk-install/jdk4py/java-runtime/bin/java" ]; then
    JAVA_BIN="/tmp/jdk-install/jdk4py/java-runtime/bin/java"
  else
    JAVA_BIN="$(command -v java || true)"
  fi
fi

mapfile -t SOURCES < <(find src/main/java -name '*.java' | sort)

if [ -n "$ECJ_JAR" ] && [ -f "$ECJ_JAR" ] && [ -n "$JAVA_BIN" ]; then
  echo "[build.sh] Компиляция через ECJ (-21)..."
  "$JAVA_BIN" -Dfile.encoding=UTF-8 -jar "$ECJ_JAR" -encoding UTF-8 -21 -proc:none -nowarn \
    -cp "$FULL_CP" -d "$BUILD_DIR" "${SOURCES[@]}"
elif command -v javac >/dev/null 2>&1; then
  echo "[build.sh] Компиляция через javac --release 21..."
  javac --release 21 -encoding UTF-8 -proc:none -cp "$FULL_CP" -d "$BUILD_DIR" "${SOURCES[@]}"
else
  echo "[build.sh] Ошибка: не найден ни ECJ (ECJ_JAR + JAVA_BIN), ни javac! Для сборки используйте также mvn package." >&2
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
