#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

SKIP_TESTS=false
CLEANUP_TEMP_KEYSTORE=false
for arg in "$@"; do
  case "$arg" in
    --skip-tests) SKIP_TESTS=true ;;
    --cleanup-ephemeral-keystore) CLEANUP_TEMP_KEYSTORE=true ;;
  esac
done

chmod +x ./gradlew

# 1. Ensure debug keystore exists (debug.keystore is gitignored by default)
if [ ! -f "$ROOT_DIR/debug.keystore" ]; then
  if [ -f "$ROOT_DIR/debug.keystore.base64" ]; then
    base64 -d "$ROOT_DIR/debug.keystore.base64" > "$ROOT_DIR/debug.keystore"
  else
    keytool -genkeypair -noprompt \
      -keystore "$ROOT_DIR/debug.keystore" \
      -alias androiddebugkey \
      -keyalg RSA -keysize 2048 -validity 10000 \
      -storepass android -keypass android \
      -dname "CN=Android Debug,O=Android,C=US"
  fi
fi

# 2. Ensure release signing keystore is available
CREATED_EPHEMERAL_UPLOAD_KEY=false
if [ -n "${ANDROID_KEYSTORE_BASE64:-}" ] && [ -z "${KEYSTORE_PATH:-}" ]; then
  export KEYSTORE_PATH="$ROOT_DIR/my-upload-key.jks"
  echo "$ANDROID_KEYSTORE_BASE64" | base64 -d > "$KEYSTORE_PATH"
  export STORE_PASSWORD="${ANDROID_STORE_PASSWORD:-}"
  export KEY_PASSWORD="${ANDROID_KEY_PASSWORD:-}"
  CREATED_EPHEMERAL_UPLOAD_KEY=true
elif [ -z "${KEYSTORE_PATH:-}" ]; then
  export KEYSTORE_PATH="$ROOT_DIR/my-upload-key.jks"
  if [ ! -f "$KEYSTORE_PATH" ]; then
    keytool -genkeypair -noprompt \
      -keystore "$KEYSTORE_PATH" \
      -alias upload \
      -keyalg RSA -keysize 2048 -validity 10000 \
      -storepass "${STORE_PASSWORD:-android}" \
      -keypass "${KEY_PASSWORD:-android}" \
      -dname "CN=Ironman Release,OU=Mobile,O=Ironman,L=SanFrancisco,S=CA,C=US"
    export STORE_PASSWORD="${STORE_PASSWORD:-android}"
    export KEY_PASSWORD="${KEY_PASSWORD:-android}"
    CREATED_EPHEMERAL_UPLOAD_KEY=true
  fi
fi

cleanup() {
  if [ "$CLEANUP_TEMP_KEYSTORE" = true ] && [ "$CREATED_EPHEMERAL_UPLOAD_KEY" = true ]; then
    rm -f "${KEYSTORE_PATH:-}"
  fi
}
trap cleanup EXIT

# 3. Compute automated semantic versionName and monotonic versionCode
if [ -z "${RELEASE_VERSION_NAME:-}" ]; then
  if [[ "${GITHUB_REF:-}" == refs/tags/v* ]]; then
    RELEASE_VERSION_NAME="${GITHUB_REF_NAME#v}"
  elif [ -n "${GITHUB_RUN_NUMBER:-}" ]; then
    RELEASE_VERSION_NAME="1.0.${GITHUB_RUN_NUMBER}"
  else
    RELEASE_VERSION_NAME="1.0.0"
  fi
fi

if [ -z "${RELEASE_VERSION_CODE:-}" ]; then
  if [ -n "${GITHUB_RUN_NUMBER:-}" ]; then
    RELEASE_VERSION_CODE="${GITHUB_RUN_NUMBER}"
  elif git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    RELEASE_VERSION_CODE="$(git rev-list --count HEAD 2>/dev/null || echo 1)"
  else
    RELEASE_VERSION_CODE="1"
  fi
fi

export RELEASE_VERSION_NAME
export RELEASE_VERSION_CODE

echo "==> Building IRONMAN release v${RELEASE_VERSION_NAME} (versionCode=${RELEASE_VERSION_CODE})"

if [ "$SKIP_TESTS" = false ]; then
  ./gradlew :app:testDebugUnitTest --no-daemon
fi

./gradlew :app:packageGithubRelease \
  -PreleaseVersionName="$RELEASE_VERSION_NAME" \
  -PreleaseVersionCode="$RELEASE_VERSION_CODE" \
  --no-daemon

echo "==> Release artifacts ready:"
ls -lh "$ROOT_DIR/app/build/outputs/github-release/"
