#!/bin/bash
# tile.sh <watch> show <index> | tap "<description>" [index]  - taps only a button of ours that is really on screen, found by its name.
W=$1; shift
show(){ adb -s $W shell "input keyevent KEYCODE_WAKEUP; sleep .5; dumpsys window | grep mCurrentFocus | grep -q sysui || input keyevent KEYCODE_HOME; sleep .5; am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index $1 >/dev/null; sleep 1.6"; }
case $1 in
 show) show $2;;
 tap) [ -n "$3" ] && show $3
  P=$(adb -s $W shell 'uiautomator dump /sdcard/u.xml >/dev/null 2>&1; cat /sdcard/u.xml; rm -f /sdcard/u.xml' | D="$2" python3 -c '
import sys,re,os
x=sys.stdin.read()
for n in re.findall(r"<node [^>]*>",x):
    if "content-desc=\"%s\""%os.environ["D"] in n or "content-desc=\"%s,"%os.environ["D"] in n:
        a=list(map(int,re.findall(r"\d+",re.search(r"bounds=\"([^\"]*)",n).group(1)))); print((a[0]+a[2])//2,(a[1]+a[3])//2); break')
  [ -n "$P" ] || { echo "not on screen: $2"; exit 1; }
  adb -s $W shell "input tap $P; sleep 2; dumpsys window | grep mCurrentFocus | sed 's/.* u0 //'"; echo "  tapped $2 at $P";;
esac
