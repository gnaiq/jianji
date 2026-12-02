#!/usr/bin/env bash
set -euo pipefail

work_dir=$(mktemp -d)
trap 'rm -rf "$work_dir"' EXIT

locate_label() {
  local label=$1
  adb shell rm -f /sdcard/annual-poster-smoke.xml
  timeout 20s adb shell uiautomator dump /sdcard/annual-poster-smoke.xml >/dev/null || return 1
  adb pull /sdcard/annual-poster-smoke.xml "$work_dir/window.xml" >/dev/null 2>&1 || return 1
  python3 - "$work_dir/window.xml" "$label" <<'PY'
import re
import sys
from xml.etree import ElementTree

for node in ElementTree.parse(sys.argv[1]).iter("node"):
    labels = [
        part.strip()
        for value in (node.get("text"), node.get("content-desc"))
        for part in (value or "").splitlines()
    ]
    if node.get("package") == "com.example.jianji" and sys.argv[2] in labels:
        left, top, right, bottom = map(int, re.findall(r"\d+", node.attrib["bounds"]))
        if right > left and bottom > top:
            print((left + right) // 2, (top + bottom) // 2)
            sys.exit(0)
sys.exit(1)
PY
}

tap_label() {
  local label=$1
  local coords x y
  for ((attempt=0; attempt<8; attempt++)); do
    if coords=$(locate_label "$label"); then
      read -r x y <<< "$coords"
      adb shell input tap "$x" "$y"
      return 0
    fi
    if [[ "$label" == "年度账单海报" ]]; then
      adb shell input swipe "$((screen_width / 2))" "$((screen_height * 3 / 4))" \
        "$((screen_width / 2))" "$((screen_height / 3))" 420
    fi
    sleep 1
  done
  echo "::error::在正式 APK 中找不到 $label"
  return 1
}

wait_for_label() {
  local label=$1
  for ((attempt=0; attempt<8; attempt++)); do
    if locate_label "$label" >/dev/null; then return 0; fi
    sleep 1
  done
  adb logcat -d -s AndroidRuntime:E
  if [[ -s "$work_dir/window.xml" ]]; then
    python3 - "$work_dir/window.xml" <<'PY_LABELS'
from sys import argv
from xml.etree import ElementTree

for node in ElementTree.parse(argv[1]).iter("node"):
    if node.get("package") == "com.example.jianji":
        for key in ("text", "content-desc"):
            if node.get(key):
                print(f"{node.get('bounds')} {node.get(key)}")
PY_LABELS
  fi
  echo "::error::未加载 $label"
  return 1
}

size=$(adb shell wm size | tr -d '\r' | tail -n 1 | awk '{print $NF}')
IFS=x read -r screen_width screen_height <<< "$size"
activity=com.example.jianji/.MainActivity
if [[ -n "${PREVIOUS_RELEASE_APK:-}" ]]; then
  adb install "$PREVIOUS_RELEASE_APK"
  adb shell am start -W -n "$activity"
  wait_for_label "设置"
  adb shell am force-stop com.example.jianji
fi

release_apk=$(find app/build/outputs/apk/release -maxdepth 1 -type f -name '*.apk' -print -quit)
test -n "$release_apk"
adb install -r "$release_apk"
adb shell am start -W -n "$activity"
wait_for_label "设置"
tap_label "记一笔"
wait_for_label "取消"
input_state=$(adb shell dumpsys input_method)
if grep -Eq 'mInputShown=true|mIsInputViewShown=true|mIsInputViewShown = true' <<< "$input_state"; then
  adb shell input keyevent KEYCODE_BACK
fi
wait_for_label "保存记账"
wait_for_label "常用分类"
tap_label "取消"
echo "Signed APK opened the quick-entry form."
tap_label "设置"
tap_label "功能管理"
tap_label "年度账单海报"
wait_for_label "隐藏金额"
echo "Signed APK opened the annual poster preview."
