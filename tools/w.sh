# prints the connected watch's adb address, reconnecting if needed
for i in $(seq 1 15); do
  D=$(adb devices | awk '$2=="device"{print $1; exit}'); [ -n "$D" ] && { echo "$D"; exit 0; }
  A=$(adb mdns services 2>/dev/null | awk '/_adb-tls-connect/{print $NF; exit}')
  [ -n "$A" ] && adb connect "$A" >/dev/null 2>&1; sleep 3
done; exit 1
