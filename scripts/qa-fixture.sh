#!/usr/bin/env bash
# Sends one fixture action to an explicitly selected device.
set -euo pipefail

if (( $# < 2 || $# % 2 != 0 )); then
  echo "Usage: $0 SERIAL ACTION [EXTRA VALUE]..." >&2
  exit 2
fi

serial=$1
action=$2
shift 2

case "$action" in
  post_bank|post_chat|post_grouped|post_reply|post_buttons|post_template|post_custom|post_vibrate|post_message|post_open|clear) ;;
  *) echo "Unknown fixture action: $action" >&2; exit 2 ;;
esac

# adb shell parses the command again on the device. Quote each String extra for that shell.
device_command="am start --user 0 -n dev.gaferneira.notificapp.qafixture/.MainActivity --es action '$action'"
while (( $# )); do
  key=${1//\'/\'\\\'\'}
  value=${2//\'/\'\\\'\'}
  device_command+=" --es '$key' '$value'"
  shift 2
done

adb -s "$serial" shell "$device_command"
