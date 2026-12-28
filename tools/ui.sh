# usage: ui.sh <watch> list | tap "<text>" | xy <x> <y> | back | shot <file>. Every touch first checks, on the watch, that NFC Kit is in front.
W=$1; shift
guard="ok=0; for i in 1 2 3 4 5 6; do dumpsys window | grep mCurrentFocus | grep -q in.vexq.nfckit/ && { ok=1; break; }; sleep .5; done; [ \$ok = 1 ] || { echo STOP_NOT_IN_FRONT; exit 9; };"
act(){ O=$(adb -s $W shell "$guard $1"); case "$O" in *STOP_NOT_IN_FRONT*) echo "STOPPED: NFC Kit is not in front"; exit 9;; esac; }
dump(){ adb -s $W shell 'uiautomator dump /sdcard/u.xml >/dev/null 2>&1; cat /sdcard/u.xml; rm -f /sdcard/u.xml' | tr '>' '\n'; }
case $1 in
 list) dump | grep -oE ' text="[^"]+"| bounds="[^"]+"' | awk '/text=/{t=$0;next}{if(t!="")print t,$0;t=""}';;
 xy) act "input tap $2 $3";;
 back) act "input keyevent KEYCODE_BACK"; sleep 1.2;;
 tap) T=$2; for try in 1 2 3 4 5; do B=$(dump | grep 'package="in.vexq.nfckit"' | grep -F "text=\"$T\"" | head -1 | grep -oE 'bounds="[^"]+"' | grep -oE '[0-9]+' | tr '\n' ' '); if [ -n "$B" ]; then set -- $B; if [ $(($4-$2)) -gt 40 ]; then act "input tap $((($1+$3)/2)) $((($2+$4)/2))"; echo "tapped: $T"; sleep 1.2; exit 0; fi; fi; act "input swipe 240 360 240 200 300"; sleep .6; done; echo "NOT FOUND: $T"; exit 1;;
 shot) adb -s $W exec-out screencap -p > $2;;
esac
