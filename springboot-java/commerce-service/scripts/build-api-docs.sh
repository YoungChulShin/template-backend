#!/bin/sh
set -eu

if [ "$#" -ne 1 ]; then
    printf '사용법: %s <상품·주문 서비스 URL>\n' "$0" >&2
    exit 2
fi

service_dir=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
output_dir="$service_dir/build/api-docs"
mkdir -p "$output_dir"
work_dir=$(mktemp -d "$output_dir/.redoc.XXXXXX")
trap 'rm -f "$work_dir/openapi.json" "$work_dir/index.html"; rmdir "$work_dir"' EXIT

curl --fail --silent --show-error --max-time 30 \
    --output "$work_dir/openapi.json" "${1%/}/v3/api-docs"
REDOCLY_TELEMETRY=off npx --yes @redocly/cli@1.34.24 build-docs "$work_dir/openapi.json" \
    --disableGoogleFont --theme.openapi.hideDownloadButton \
    '--theme.openapi.theme.colors.primary.main=#245b78' --output "$work_dir/index.html"

node --input-type=module - "$work_dir/index.html" <<'NODE'
import { readFile, writeFile } from 'node:fs/promises';

const htmlPath = process.argv[2];
const html = await readFile(htmlPath, 'utf8');
const scriptTag = html.match(/<script src="(https:\/\/cdn\.redocly\.com\/redoc\/v2\.[\d.]+\/bundles\/redoc\.standalone\.js)"><\/script>/);
if (!scriptTag) throw new Error('Redoc 2 스크립트 주소를 찾을 수 없습니다.');

const response = await fetch(scriptTag[1], { signal: AbortSignal.timeout(30_000) });
if (!response.ok) throw new Error(`Redoc 스크립트를 가져오지 못했습니다. HTTP ${response.status}`);

const bundle = (await response.text()).replace(/<\/script/gi, '<\\/script');
await writeFile(htmlPath, html.replace(scriptTag[0], () => `<script>${bundle}</script>`));
NODE

mv -- "$work_dir/index.html" "$output_dir/index.html"
printf 'Redoc 문서 생성 완료: %s\n' "$output_dir/index.html"
