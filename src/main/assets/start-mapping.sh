#!/system/bin/sh
helper=$1
binary=$2
log=$3
shift 3
front=
rear=
mask_pid=
native_pid=
for event in /sys/class/input/event*; do
    case "$(cat "$event/device/name" 2>/dev/null)" in
        Xiaomi_Touch_Input_0) front=/dev/input/${event##*/};;
        Xiaomi_Touch_Input_1) rear=/dev/input/${event##*/};;
    esac
done
: > "$log" || exit 1
if [ -z "$front" ] || [ -z "$rear" ]; then
    echo INPUT_NOT_FOUND >> "$log"
    exit 1
fi
cleanup() {
    [ -z "$native_pid" ] || kill "$native_pid" 2>/dev/null
    if [ -n "$mask_pid" ]; then
        kill "$mask_pid" 2>/dev/null
        wait "$mask_pid" 2>/dev/null
        cmd display power-reset 1 >> "$log" 2>&1
    fi
}
trap cleanup EXIT
CLASSPATH="$helper" setsid app_process /system/bin com.backpad.RearMap \
    --dev "$rear" --rear 1 --rearw 976 --rearh 596 --mask --power --no-inject --seconds 86400 \
    >> "$log" 2>&1 < /dev/null &
mask_pid=$!
for i in 1 2 3 4 5 6 7 8; do
    kill -0 "$mask_pid" 2>/dev/null || exit 1
    grep -qF 'blackout applied' "$log" && break
    sleep 0.25
done
grep -qF 'blackout applied' "$log" || exit 1
setsid "$binary" --front "$front" --rear "$rear" \
    --mainw 1200 --mainh 2608 --rearw 976 --rearh 596 "$@" \
    >> "$log" 2>&1 < /dev/null &
native_pid=$!
for i in 1 2 3 4; do
    kill -0 "$native_pid" 2>/dev/null || exit 1
    grep -qF '[native] running' "$log" && break
    sleep 0.25
done
grep -qF '[native] running' "$log" && grep -qF 'rear grab=1' "$log" || exit 1
kill -0 "$mask_pid" 2>/dev/null && kill -0 "$native_pid" 2>/dev/null || exit 1
trap - EXIT
exit 0