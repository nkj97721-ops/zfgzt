#!/system/bin/sh
PATH="${PATH:-/system/bin}:/system/bin"
export PATH
[ "$(id -u)" = 2000 ] || { echo "Use a standard ADB shell for this activation (uid=$(id -u))"; exit 41; }
CR=$(printf '\r')
find_apk() {
  while IFS= read -r LINE; do
    LINE=${LINE%"$CR"}
    case "$LINE" in
      package:*) printf '%s\n' "${LINE#package:}"; return 0 ;;
    esac
  done
  return 1
}
APK=$(pm path cn.paperfly.workbench | find_apk)
[ -n "$APK" ] || APK=$(pm path --user 0 cn.paperfly.workbench | find_apk)
[ -n "$APK" ] || APK=$(cmd package path cn.paperfly.workbench | find_apk)
[ -n "$APK" ] || { echo 'OpenWorkbench is not installed'; exit 42; }
[ -x /system/bin/app_process ] || command -v app_process >/dev/null 2>&1 || { echo 'app_process is unavailable'; exit 43; }
PID_FILE=/data/local/tmp/paperfly-workbench-server.pid
if [ -f "$PID_FILE" ]; then
  OLD=$(cat "$PID_FILE")
  case "$OLD" in ''|*[!0-9]*) ;; *)
    NAME=$(tr '\000' ' ' 2>/dev/null < /proc/$OLD/cmdline)
    case "$NAME" in paperfly_workbench_server*) kill "$OLD" 2>/dev/null; sleep 1 ;; esac
  esac
fi
CLASSPATH="$APK" nohup app_process /system/bin cn.paperfly.workbench.StandaloneServer \
  > /data/local/tmp/paperfly-workbench-server.log 2>&1 < /dev/null &
echo $! > "$PID_FILE"
echo 'OpenWorkbench helper started. Open the app to check activation.'
