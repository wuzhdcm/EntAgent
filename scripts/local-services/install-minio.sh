#!/usr/bin/env bash
set -euo pipefail

VERSION=RELEASE.2024-12-18T13-15-44Z
BASE_URL="https://github.com/minio/minio/releases/download/$VERSION"
DOWNLOAD_DIR=/opt/ragent-downloads
BINARY_NAME="minio.linux-amd64.$VERSION"

mkdir -p "$DOWNLOAD_DIR"

download_release_asset() {
  local name=$1
  local output=$2
  local asset_url=''

  for _ in $(seq 1 12); do
    asset_url=$(curl -4 -fsSI --connect-timeout 12 --max-time 25 \
      "$BASE_URL/$name" 2>/dev/null \
      | awk 'BEGIN { IGNORECASE=1 } /^location:/ { sub(/^location:[[:space:]]*/, ""); sub(/\r$/, ""); print; exit }')
    if [[ "$asset_url" == https://release-assets.githubusercontent.com/* ]]; then
      break
    fi
    sleep 2
  done

  if [[ "$asset_url" != https://release-assets.githubusercontent.com/* ]]; then
    echo "Unable to resolve GitHub release asset URL for $name" >&2
    return 1
  fi

  curl -4 -fL --connect-timeout 20 --retry 5 --retry-delay 3 \
    -o "$output" "$asset_url"
}

download_release_asset "$BINARY_NAME" "$DOWNLOAD_DIR/$BINARY_NAME"
download_release_asset "$BINARY_NAME.sha256sum" "$DOWNLOAD_DIR/$BINARY_NAME.sha256sum"

cd "$DOWNLOAD_DIR"
sed "s#  minio\.$VERSION\$#  $BINARY_NAME#" "$BINARY_NAME.sha256sum" | sha256sum -c -
install -m 0755 "$BINARY_NAME" /usr/local/bin/minio
/usr/local/bin/minio --version
