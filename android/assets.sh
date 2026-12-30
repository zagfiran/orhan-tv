#!/bin/bash
# Web uygulamasını ve oynatıcı kitaplıklarını APK'nın içine koyar
set -euo pipefail
cd "$(dirname "$0")"; A="$PWD/app/src/main/assets"; rm -rf "$A"; mkdir -p "$A"; cp ../index.html "$A/"
T=$(mktemp -d); cd "$T"; npm pack --silent hls.js@1.5.17 mpegts.js@1.7.3 >/dev/null
tar xzf hls.js-1.5.17.tgz package/dist/hls.min.js -O > "$A/hls.min.js"
tar xzf mpegts.js-1.7.3.tgz package/dist/mpegts.js -O > "$A/mpegts.js"
sed -i 's#https://cdn.jsdelivr.net/npm/hls.js@1/dist/hls.min.js#hls.min.js#;s#https://cdn.jsdelivr.net/npm/mpegts.js@1/dist/mpegts.js#mpegts.js#' "$A/index.html"
if grep -q cdn.jsdelivr "$A/index.html"; then echo "CDN adresi kaldı"; exit 1; fi
test -s "$A/hls.min.js" && test -s "$A/mpegts.js"
