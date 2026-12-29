#!/system/bin/sh
# Only BackPad's native mapper and rear mask own this session.
mask_pids() {
    ps -A -o PID,ARGS | awk '$2 == "app_process" && $4 == "com.backpad.RearMap" {print $1}'
}
native=$(pidof libbackpad_input.so)
mask=$(mask_pids)
if [ "$1" = recover ] && [ -n "$native" ] && [ -n "$mask" ]; then exit 22; fi
if [ "$1" = prepare ] && [ -z "$native$mask" ]; then exit 0; fi
for p in $native $mask; do kill "$p" 2>/dev/null; done
for i in 1 2 3 4 5 6 7 8; do
    native=$(pidof libbackpad_input.so)
    mask=$(mask_pids)
    [ -z "$native$mask" ] && break
    sleep 0.25
done
[ -z "$native$mask" ] || exit 20

# SIGTERM may skip the app_process shutdown hook. Release the override even
# if the mask has already disappeared. Never force display 1 on or off.
rear_aligned() {
    dumpsys display | awk '
        /mBaseDisplayInfo=.*displayId 1,/ {
            for (i=1; i<NF; i++) if ($i=="committedState") {
                actual=$(i+1); sub(/,.*/, "", actual)
            }
        }
        /^  mDisplayId=[0-9]+$/ { split($0,d,"="); id=d[2] }
        /^  mScreenState=/ && id=="1" { split($0,s,"="); expected=s[2] }
        END { exit !(actual!="" && actual==expected) }
    '
}
for delay in 0.12 0.35 0.65; do
    cmd display power-reset 1 || continue
    sleep "$delay"
    rear_aligned && exit 0
done
exit 21
