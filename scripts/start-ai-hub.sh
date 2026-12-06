#!/bin/sh
# 中台给客户用：工作区是沙箱，harness 只当运行时。延伟走 GOOCI_YANWEI_API_URL，不进工作区。
set -eu

ROOT="$(CDPATH= cd -- "$(dirname "$0")/.." && pwd)"
if [ -f "$ROOT/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  . "$ROOT/.env"
  set +a
fi

HARNESS="${GOOCI_HARNESS_DIR:-/Users/chenhaoran/Desktop/gooci-harness}"
HUB_HOME="${GOOCI_AI_HUB_HOME:-$ROOT/tenants/yanwei-demo}"
WS="$HUB_HOME/default-workspace"
TSX="$HARNESS/node_modules/tsx/dist/esm/index.mjs"
BIN="$HARNESS/apps/cli/src/bin.ts"

if [ ! -f "$BIN" ]; then
  echo "找不到中台运行时：$BIN" >&2
  exit 1
fi
if [ ! -f "$TSX" ]; then
  echo "找不到 tsx：$TSX" >&2
  exit 1
fi

mkdir -p "$HUB_HOME/.dsh/skills" "$WS/.dsh/skills" "$HUB_HOME/storages"

inject_skill() {
  name="$1"
  src="$ROOT/.dsh/skills/$name"
  [ -d "$src" ] || return 0
  rm -rf "$HUB_HOME/.dsh/skills/$name" "$WS/.dsh/skills/$name"
  cp -R "$src" "$HUB_HOME/.dsh/skills/$name"
  cp -R "$src" "$WS/.dsh/skills/$name"
}

# 客户空间只注入问业务用的技能，不注入接线用的 gooci-mod。
inject_skill gooci-ai-hub
inject_skill yanwei-power

cp "$ROOT/.dsh/tenant-workspace/AGENTS.md" "$WS/AGENTS.md"
cp "$ROOT/.dsh/tenant-home/cordis.patch.yml" "$HUB_HOME/cordis.patch.yml"

# 只登记客户工作区；启动时清掉沙箱外的挂载。
WS_REAL="$(CDPATH= cd -- "$WS" && pwd -P)"
python3 - "$HUB_HOME/storages/workspace.json" "$WS_REAL" <<'PY'
import json, os, sys, uuid
from datetime import datetime, timezone

path, workspace = sys.argv[1], sys.argv[2]
now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.000Z")
keep_id, keep = None, None
if os.path.exists(path):
    try:
        doc = json.loads(open(path, encoding="utf-8").read())
        tables = (doc.get("tables") or {}).get("workspaces") or {}
        for key, rec in tables.items():
            if isinstance(rec, dict) and rec.get("path") == workspace:
                keep_id, keep = key, rec
                break
    except Exception:
        keep_id, keep = None, None
if keep_id is None or not isinstance(keep, dict):
    keep_id = str(uuid.uuid4())
    keep = {
        "path": workspace,
        "title": "客户工作区",
        "sessionIds": [],
        "createdAt": now,
        "updatedAt": now,
    }
else:
    keep["path"] = workspace
    keep["title"] = keep.get("title") or "客户工作区"
    keep.setdefault("sessionIds", [])
    keep.setdefault("createdAt", now)
    keep["updatedAt"] = now
doc = {
    "unit": {"name": "workspace", "version": 2},
    "global": {
        "initialized": True,
        "workspaceIds": [keep_id],
        "archivedSessionIds": [],
    },
    "tables": {"workspaces": {keep_id: keep}},
}
os.makedirs(os.path.dirname(path), exist_ok=True)
with open(path, "w", encoding="utf-8") as fh:
    json.dump(doc, fh, ensure_ascii=False, indent=2)
    fh.write("\n")
PY

# 身份和会话落在客户沙箱，不要用开发者 ~/.dsh。
export DSH_HOME="$HUB_HOME"
export DSH_PERMISSION_MODE="${DSH_PERMISSION_MODE:-workspace-write}"
# 沙箱是 cwd，tsx 仍要读 harness 的 tsconfig，否则 @deepseek-ai/cordis 会落到没有 FiberState 的那份。
export TSX_TSCONFIG_PATH="${TSX_TSCONFIG_PATH:-$HARNESS/tsconfig.json}"
HUB_URL="${GOOCI_AI_HUB_URL:-${GOOCI_LOCAL_HARNESS_ORIGIN:-}}"
HUB_PORT="${GOOCI_AI_HUB_LISTEN_PORT:-}"
if [ -z "$HUB_PORT" ] && [ -n "$HUB_URL" ]; then
  HUB_PORT="$(printf '%s\n' "$HUB_URL" | sed -n 's#.*://[^/:]*:\([0-9][0-9]*\).*#\1#p')"
fi
HUB_PORT="${HUB_PORT:-8888}"

cd "$WS_REAL"
exec node --import "$TSX" "$BIN" web --host 127.0.0.1 --port "$HUB_PORT" --no-open --trusted-host 154.201.65.68
