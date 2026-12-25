#!/usr/bin/env bash
set -euo pipefail

# Read-only helper to pull recent screenshots / screen recordings from MEIZU 20
# directly into ./review_inbox/ without touching device UI or camera photos.
# Usage:
#   ./scripts/pull_review_media.sh --screenshots 2 [--any-app] [--dry-run]
#   ./scripts/pull_review_media.sh --videos 1 [--dry-run]
#   ./scripts/pull_review_media.sh --latest 3 [--any-app] [--dry-run]
#   ./scripts/pull_review_media.sh --clear

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
INBOX_DIR="$REPO_ROOT/review_inbox"
SCREENSHOT_DIR="/sdcard/Pictures/Screenshots"
VIDEO_DIR="/sdcard/Movies/Screenrecords"
APP_PKG="com.squartor.reader"

NUM_SCREENSHOTS=0
NUM_VIDEOS=0
NUM_LATEST=0
ANY_APP=0
DRY_RUN=0
DO_CLEAR=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --screenshots|-s)
      NUM_SCREENSHOTS="${2:-1}"
      shift 2
      ;;
    --videos|-v)
      NUM_VIDEOS="${2:-1}"
      shift 2
      ;;
    --latest|-l)
      NUM_LATEST="${2:-1}"
      shift 2
      ;;
    --any-app|-a)
      ANY_APP=1
      shift
      ;;
    --dry-run|-n)
      DRY_RUN=1
      shift
      ;;
    --clear|-c)
      DO_CLEAR=1
      shift
      ;;
    --help|-h)
      sed -n '3,11p' "$0"
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 2
      ;;
  esac
done

mkdir -p "$INBOX_DIR"

if [[ "$DO_CLEAR" -eq 1 ]]; then
  rm -rf "${INBOX_DIR:?}"/*
  echo "Cleared $INBOX_DIR"
  if [[ "$NUM_SCREENSHOTS" -eq 0 && "$NUM_VIDEOS" -eq 0 && "$NUM_LATEST" -eq 0 ]]; then
    exit 0
  fi
fi

if [[ "$NUM_SCREENSHOTS" -eq 0 && "$NUM_VIDEOS" -eq 0 && "$NUM_LATEST" -eq 0 ]]; then
  NUM_LATEST=1
fi

DEVICE_MODEL="${SQUARTOR_ADB_MODEL:-MEIZU_20}"
TID="$(timeout 10s adb devices -l | awk -v m="model:${DEVICE_MODEL}" '$2=="device" && index($0, m) { for(i=1;i<=NF;i++) if($i ~ /^transport_id:/){sub(/^transport_id:/,"",$i); print $i; exit} }')"
if [[ -z "$TID" ]]; then
  echo "ERROR: ${DEVICE_MODEL} not found in 'adb devices -l'." >&2
  exit 1
fi

pull_list() {
  local remote_path
  while IFS= read -r remote_path; do
    [[ -z "$remote_path" ]] && continue
    local base
    base="$(basename "$remote_path")"
    if [[ "$DRY_RUN" -eq 1 ]]; then
      echo "[dry-run] $remote_path"
    else
      timeout 60s adb -t "$TID" pull "$remote_path" "$INBOX_DIR/$base" >/dev/null
      echo "$INBOX_DIR/$base"
    fi
  done
}

if [[ "$NUM_SCREENSHOTS" -gt 0 ]]; then
  if [[ "$ANY_APP" -eq 1 ]]; then
    timeout 15s adb -t "$TID" shell "ls -1t '$SCREENSHOT_DIR' 2>/dev/null | grep -iE '\.(png|jpe?g|webp)$' | head -n '$NUM_SCREENSHOTS' | sed 's|^|$SCREENSHOT_DIR/|'" | tr -d '\r' | pull_list
  else
    timeout 15s adb -t "$TID" shell "ls -1t '$SCREENSHOT_DIR' 2>/dev/null | grep -iE '${APP_PKG}.*\.(png|jpe?g|webp)$' | head -n '$NUM_SCREENSHOTS' | sed 's|^|$SCREENSHOT_DIR/|'" | tr -d '\r' | pull_list
  fi
fi

if [[ "$NUM_VIDEOS" -gt 0 ]]; then
  timeout 15s adb -t "$TID" shell "ls -1t '$VIDEO_DIR' 2>/dev/null | grep -iE '\.(mp4|mkv|webm)$' | head -n '$NUM_VIDEOS' | sed 's|^|$VIDEO_DIR/|'" | tr -d '\r' | pull_list
fi

if [[ "$NUM_LATEST" -gt 0 ]]; then
  # Only stat the newest N candidates from each directory (instant even with 1000+ historical screenshots)
  if [[ "$ANY_APP" -eq 1 ]]; then
    SCREEN_FILTER='\.(png|jpe?g|webp)$'
  else
    SCREEN_FILTER="${APP_PKG}.*\.(png|jpe?g|webp)$"
  fi
  timeout 15s adb -t "$TID" shell "
    {
      ls -1t '$SCREENSHOT_DIR' 2>/dev/null | grep -iE '$SCREEN_FILTER' | head -n '$NUM_LATEST' | sed 's|^|$SCREENSHOT_DIR/|'
      ls -1t '$VIDEO_DIR' 2>/dev/null | grep -iE '\.(mp4|mkv|webm)$' | head -n '$NUM_LATEST' | sed 's|^|$VIDEO_DIR/|'
    } | while IFS= read -r f; do
      [ -f \"\$f\" ] || continue
      printf '%s\t%s\n' \"\$(stat -c '%Y' \"\$f\" 2>/dev/null || echo 0)\" \"\$f\"
    done | sort -rn | head -n '$NUM_LATEST' | cut -f2-
  " | tr -d '\r' | pull_list
fi
