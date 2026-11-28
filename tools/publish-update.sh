#!/usr/bin/env bash
# 发布自动更新：把 APK 和 update.json 传到 Cloudflare R2（公网 https://dl.handemu.com）
#
# 用法：
#   tools/publish-update.sh <apk路径> <versionCode> <versionName> [更新日志…]
# 例：
#   tools/publish-update.sh dist/云相册瘦身-1.0.24-release.apk 25 1.0.24 "新增自动更新" "外观上移"
#
# 依赖：curl + sha256sum
set -euo pipefail

CFT="${CFT:-cfat_x0rvBsRJgiHIMKyHI8HOFYEPIy2P33tEwPFtlDyKc9640197}"
ACC="${ACC:-f7ef343bb134c6856c799e81d43ca14d}"
BUCKET="${BUCKET:-handemu-app-releases}"
PREFIX="demuslim"

APK="$1"; CODE="$2"; NAME="$3"; shift 3
[ -f "$APK" ] || { echo "找不到 APK: $APK"; exit 1; }

SIZE=$(stat -c%s "$APK" 2>/dev/null || stat -f%z "$APK")
SHA=$( (sha256sum "$APK" 2>/dev/null || shasum -a 256 "$APK") | awk '{print $1}')
FNAME=$(basename "$APK")
# 文件名转 ASCII，避免 CDN 上的中文 URL 编码坑
SAFE=$(printf '%s' "$FNAME" | sed 's/云相册瘦身/DemuSlim/g' | tr ' ' '-')
KEY="$PREFIX/$NAME/$SAFE"

echo "→ 上传 APK ($SIZE 字节) 到 r2://$BUCKET/$KEY"
curl -sS -X PUT -H "Authorization: Bearer $CFT" \
  -H "Content-Type: application/vnd.android.package-archive" \
  --data-binary @"$APK" \
  "https://api.cloudflare.com/client/v4/accounts/$ACC/r2/buckets/$BUCKET/objects/$KEY" > /dev/null

python3 - "$CODE" "$NAME" "$KEY" "$SIZE" "$SHA" "$@" > /tmp/update.json <<'PY'
import json, sys
code, name, key, size, sha = sys.argv[1:6]
logs = sys.argv[6:]
print(json.dumps({
    "versionCode": int(code),
    "versionName": name,
    "apk": key.split('/', 1)[1],
    "size": int(size),
    "sha256": sha,
    "changelog": logs,
}, ensure_ascii=False, indent=2))
PY

echo "→ 上传 update.json"
curl -sS -X PUT -H "Authorization: Bearer $CFT" \
  -H "Content-Type: application/json" -H "Cache-Control: no-store" \
  --data-binary @/tmp/update.json \
  "https://api.cloudflare.com/client/v4/accounts/$ACC/r2/buckets/$BUCKET/objects/$PREFIX/update.json" > /dev/null

echo "✓ 已发布 $NAME ($CODE)"
echo "  清单 https://dl.handemu.com/$PREFIX/update.json"
echo "  安装 https://dl.handemu.com/$PREFIX/$PREFIX/$KEY"
echo "  sha256 $SHA"
