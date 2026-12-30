#!/bin/bash
# Plays by itself in the real game, without a screen, next to ChaosSuper and HeroVR, and takes pictures. Run by hand: Actions > client-check.
export LIBGL_ALWAYS_SOFTWARE=1 DISPLAY=:99 ALSOFT_DRIVERS=null
Xvfb :99 -screen 0 1280x720x24 >/dev/null 2>&1 & sleep 2
MODE=${1:-solo}
trap "pkill -f fabric-server; pkill -f \"tail -f /dev/null\"; pkill Xvfb; true" EXIT
rm -rf run/saves; mkdir -p run/mods run/saves run/config/rhythmmod/import srv/mods
cd srv
curl -sSLo installer.jar https://maven.fabricmc.net/net/fabricmc/fabric-installer/1.0.3/fabric-installer-1.0.3.jar
java -jar installer.jar server -mcversion 1.21.1 -loader 0.16.14 -downloadMinecraft >/dev/null
curl -sSLo mods/fabric-api.jar "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.116.4%2B1.21.1/fabric-api-0.116.4%2B1.21.1.jar"
cp mods/fabric-api.jar ../run/mods/
cp $(ls ../build/libs/encore-edition-*.jar | grep -v sources) mods/
echo eula=true > eula.txt; printf 'online-mode=false\nlevel-type=minecraft\\:flat\ngenerate-structures=false\nspawn-protection=0\n' > server.properties
{ sleep 40; echo "forceload add -32 -32 32 32"; sleep 3; for c in "gamerule doDaylightCycle false" "gamerule doMobSpawning false" "gamerule doWeatherCycle false" "gamerule spawnRadius 0" "time set 13200" "setworldspawn 0 -60 0 0" "kill @e[type=!player]" \
  "fill -9 -61 -7 9 -61 5 polished_blackstone" "fill -7 -61 -4 7 -61 3 rhythmmod:dance_floor_magenta" "fill -5 -61 -3 5 -61 2 rhythmmod:dance_floor_cyan" "fill -9 -60 -7 9 -54 -7 black_concrete" "fill -8 -60 -6 -7 -57 -6 rhythmmod:speaker[facing=south]" "fill 7 -60 -6 8 -57 -6 rhythmmod:speaker[facing=south]" "save-all flush"; do echo "$c"; sleep 1; done; sleep 4; echo stop; } | timeout 200 java -Xmx2G -jar fabric-server-launch.jar nogui > ../world.log 2>&1
if [ $MODE = duo ]; then
  tail -f /dev/null | java -Xmx2G -jar fabric-server-launch.jar nogui > ../server.log 2>&1 &
fi
cp -r world ../run/saves/solo; rm -f ../run/saves/solo/session.lock; cd ..
printf 'version:3955\nonboardAccessibility:false\nnarrator:0\npauseOnLostFocus:false\nrenderDistance:6\ntutorialStep:none\nskipMultiplayerWarning:true\njoinedFirstServer:true\nguiScale:2\nsoundCategory_master:0.0\nmaxFps:60\n' > run/options.txt
echo '{"hat":true,"met":true}' > run/config/rhythmmod/settings.json
rm -f run/mods/chaossuper* run/mods/herovr*; [ $MODE = duo ] || cp run/others/*.jar run/mods/ 2>/dev/null || true
# a beat at 120 in every kind of audio
I=run/config/rhythmmod/import
ffmpeg -loglevel error -y -f lavfi -i "aevalsrc='0.8*sin(2*PI*(60+90*exp(-mod(t,1)*30))*mod(t,1))*exp(-mod(t,1)*9)+0.5*(random(0)*2-1)*exp(-mod(t+0.5,1)*22)+0.3*sin(2*PI*(220+110*mod(floor(t*2),4))*t)*exp(-mod(t,0.5)*6)':s=44100:d=40" /tmp/beat.wav
cp /tmp/beat.wav "$I/Test - Wav.wav"
for e in mp3 flac ogg opus m4a; do ffmpeg -loglevel error -y -i /tmp/beat.wav "$I/Test - ${e^}.$e"; done
# the same made-up FNF week mod as zip, 7z, rar and tar.gz
KINDS=; [ $MODE = solo ] && KINDS="zip 7z rar tgz"; [ $MODE = weeks ] && KINDS=7z
for k in $KINDS; do python3 tools/ci/fnf_mod.py /tmp/fnf_$k $k; (cd /tmp/fnf_$k; case $k in zip) zip -qr mod.zip *;; 7z) 7z a -bd mod.7z * >/dev/null;; rar) rar a -r -idq mod.rar * ;; tgz) tar czf mod.tar.gz *;; esac; for f in mod.*; do cp $f "$OLDPWD/$I/week-$k.${f#mod.}"; done); done
ls -la $I
if [ $MODE = duo ]; then
  rm -rf /tmp/g; cp -r . /tmp/g; rm -rf /tmp/g/run/config/rhythmmod/import; echo '{}' > /tmp/g/run/config/rhythmmod/settings.json
  (cd /tmp/g && timeout 480 ./gradlew packedClient -Pdemo=guest --no-daemon > guest.log 2>&1) &
  timeout 480 ./gradlew packedClient -Pdemo=host --no-daemon > client.log 2>&1; sleep 8
  mkdir -p shots; cp run/screenshots/*.png /tmp/g/run/screenshots/*.png shots/; (cd shots && mogrify -format jpg -quality 82 *.png && rm *.png)
  for f in client.log /tmp/g/guest.log server.log; do echo "== $f"; grep -E "DEMO|Rhythm Mod|rhythmmod|Exception|joined|left the" $f | grep -viE "realms|telemetry|authlib" | cut -c1-900 | tail -40; done
  grep -q "DEMO finished" client.log && grep -q "DEMO finished" /tmp/g/guest.log; exit $?
fi
sudo modprobe uinput 2>/dev/null || { sudo apt-get install -y -qq linux-modules-extra-$(uname -r) >/dev/null 2>&1; sudo modprobe uinput; }
rm -f run/pad-*; sudo python3 tools/ci/pad.py "$PWD/run" > pad.log 2>&1 & sleep 1
if [ $MODE = wii ]; then
  sudo modprobe uhid || { sudo apt-get install -y -qq linux-modules-extra-$(uname -r) >/dev/null 2>&1; sudo modprobe uhid; }
  sudo modprobe hid-wiimote 2>/dev/null && echo "with the kernel's own driver"
  rm -f run/wii-*; sudo python3 tools/ci/wiimote.py "$PWD/run" > wii.log 2>&1 &
  python3 tools/ci/rgb_keyboard.py > rgb.log 2>&1 &
fi
if [ $MODE = rails ] || [ $MODE = aim ]; then
  sudo modprobe uhid || { sudo apt-get install -y -qq linux-modules-extra-$(uname -r) >/dev/null 2>&1; sudo modprobe uhid; }
  W=$(modinfo -n hid_wiimote 2>/dev/null); [ -n "$W" ] && sudo mv "$W" /tmp/ && sudo depmod && echo "Linux's own driver is out of the way" # it keeps putting the MotionPlus to sleep
  sudo modprobe hid_generic; echo 1 | sudo tee /sys/module/hid/parameters/ignore_special_drivers >/dev/null; (sleep 6; ls /dev/hidraw*; lsmod | grep hid) > hid.log 2>&1 &
  which xdotool >/dev/null || sudo apt-get install -y -qq xdotool >/dev/null 2>&1
  rm -f run/wii-* run/aim-* run/rails-*; sudo python3 tools/ci/wiimote.py "$PWD/run" rails > wii.log 2>&1 &
  python3 tools/ci/mouse.py "$PWD/run" > mouse.log 2>&1 &
fi
( for i in $(seq 100); do sleep 4; curl -s -m 2 http://localhost:36505/ -o page.html && [ -s page.html ] && break; done; for k in 1 2 3 4 5 6; do curl -sN -m 25 "http://localhost:36505/events?w=36&h=5&hat=1" >> hat.txt; done ) &
python3 tools/ci/adofai_level.py /tmp/lvl && (cd /tmp/lvl && zip -qr "$OLDPWD/$I/level.zip" .)
[ $MODE = solo ] && DEMO=-Pdemo || DEMO=-Pdemo=$MODE
(timeout 1020 ./gradlew packedClient $DEMO --no-daemon > client.log 2>&1)
mkdir -p shots; cp run/screenshots/*.png shots/ 2>/dev/null; (cd shots && mogrify -format jpg -quality 82 *.png && rm *.png)
grep -E "DEMO|Rhythm Mod|rhythmmod|Exception|ERROR|mixin" client.log | grep -viE "realms|telemetry|authlib|narrator|refmap" | cut -c1-260 | head -120
echo "controller:"; tail -5 pad.log; echo "hat page $(wc -c < page.html) bytes, $(grep -c data hat.txt) pictures, $(grep data hat.txt | sort -u | wc -l) different"
[ $MODE = rails -o $MODE = aim ] && { echo "mouse:"; tail -5 mouse.log; echo "remote:"; tail -12 wii.log; cat hid.log; }
[ $MODE = wii ] && { echo "remote:"; tail -30 wii.log; echo "keyboard:"; tail -12 rgb.log; }
grep -q "DEMO finished" client.log
