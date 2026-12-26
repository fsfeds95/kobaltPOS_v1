#!/usr/bin/env bash
set -euo pipefail

# Empaqueta los APKs locales por versión en releases/<tag>/ sin borrar versiones anteriores.
# La carpeta releases/ está excluida en .gitignore para mantener liviano el repositorio.

BUILD_FILE="app/build.gradle.kts"
if [ ! -f "$BUILD_FILE" ]; then
  echo "Error: No se encontró $BUILD_FILE. Ejecuta este script desde la raíz del proyecto." >&2
  exit 1
fi

SKIP_GRADLE="${SKIP_GRADLE:-false}"
if [ "$SKIP_GRADLE" != "true" ]; then
  echo "==> Compilando kobaltPOS..."
  ./gradlew assembleDebug --no-daemon
  if [ -n "${KEYSTORE_PATH:-}" ] && [ -f "${KEYSTORE_PATH}" ] && [ -n "${STORE_PASSWORD:-}" ] && [ -n "${KEY_PASSWORD:-}" ]; then
    echo "==> Credenciales de firma release detectadas. Compilando assembleRelease..."
    ./gradlew assembleRelease --no-daemon
  fi
fi

METADATA_FILE="app/build/outputs/apk/debug/output-metadata.json"
if [ -f "$METADATA_FILE" ]; then
  VERSION_CODE=$(sed -nE 's/^[[:space:]]*"versionCode":[[:space:]]*([0-9]+).*/\1/p' "$METADATA_FILE" | head -n 1)
  VERSION_NAME_RAW=$(sed -nE 's/^[[:space:]]*"versionName":[[:space:]]*"([^"]+)".*/\1/p' "$METADATA_FILE" | head -n 1)
fi

if [ -z "${VERSION_CODE:-}" ] || [ -z "${VERSION_NAME_RAW:-}" ]; then
  VERSION_CODE=$(sed -nE 's/^[[:space:]]*versionCode[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p' "$BUILD_FILE" | head -n 1)
  VERSION_NAME_RAW=$(sed -nE 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' "$BUILD_FILE" | head -n 1)
fi

if [ -z "$VERSION_CODE" ] || [ -z "$VERSION_NAME_RAW" ]; then
  echo "Error: No se pudo extraer versionCode o versionName desde $METADATA_FILE ni $BUILD_FILE." >&2
  exit 1
fi

SEMVER=$(echo "$VERSION_NAME_RAW" | sed -nE 's/.*([0-9]+\.[0-9]+\.[0-9]+).*/\1/p' | head -n 1)
if [ -z "$SEMVER" ]; then
  SEMVER=$(echo "$VERSION_NAME_RAW" | tr -cd 'A-Za-z0-9._-')
fi

TAG="v${SEMVER}"
SLUG="kobaltPOS-${TAG}-build${VERSION_CODE}"
OUT_DIR="releases/${TAG}"

if [ -d "$OUT_DIR" ] && [ "${ALLOW_OVERWRITE_SAME_VERSION:-false}" != "true" ]; then
  echo "Aviso: La carpeta $OUT_DIR ya existe. Para conservar versiones anteriores intactas, no se sobrescribe." >&2
  echo "Usa ALLOW_OVERWRITE_SAME_VERSION=true solo si necesitas regenerar esta misma versión." >&2
  exit 1
fi

echo "==> Empaquetando kobaltPOS ${VERSION_NAME_RAW} (build ${VERSION_CODE}) en ${OUT_DIR}/..."

mkdir -p "$OUT_DIR"

DEBUG_SRC="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -f "$DEBUG_SRC" ]; then
  echo "Error: No se encontró $DEBUG_SRC" >&2
  exit 1
fi
cp "$DEBUG_SRC" "${OUT_DIR}/${SLUG}-debug.apk"

RELEASE_SRC="app/build/outputs/apk/release/app-release.apk"
if [ -f "$RELEASE_SRC" ] && [ -n "${STORE_PASSWORD:-}" ] && [ -n "${KEY_PASSWORD:-}" ]; then
  cp "$RELEASE_SRC" "${OUT_DIR}/${SLUG}-release.apk"
  echo "==> APK release incluido: ${OUT_DIR}/${SLUG}-release.apk"
else
  echo "==> Aviso: APK release omitido (define KEYSTORE_PATH, STORE_PASSWORD y KEY_PASSWORD para firmarlo)."
fi

(
  cd "$OUT_DIR"
  sha256sum *.apk > SHA256SUMS.txt
)

echo "==> Paquete local listo en: ${OUT_DIR}/"
ls -lh "$OUT_DIR"
cat "${OUT_DIR}/SHA256SUMS.txt"
