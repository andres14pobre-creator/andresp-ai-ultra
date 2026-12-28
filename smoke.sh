set -x
mkdir -p out
SDK=$ANDROID_HOME; export PATH=$SDK/platform-tools:$SDK/emulator:$SDK/cmdline-tools/latest/bin:$PATH
IMG="system-images;android-34;google_apis;x86_64"
yes | sdkmanager --install "$IMG" emulator platform-tools >/dev/null
export ANDROID_AVD_HOME=$HOME/.android/avd; mkdir -p $ANDROID_AVD_HOME
echo no | avdmanager create avd -n t -k "$IMG" -d pixel_5
nohup emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 >out/emu.txt 2>&1 &
timeout 420 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
sleep 15
P=com.andresp.aiultra
adb install app.apk
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n $P/.MainActivity | tee out/start.txt
sleep 12
cat > /tmp/t.py <<'P'
import subprocess as s,re,time
def sh(*a): return s.run(['adb',*a],capture_output=True)
def shot(n): open(f'out/{n}.png','wb').write(sh('exec-out','screencap','-p').stdout)
def nodes():
    for _ in range(3):
        sh('shell','uiautomator','dump','/sdcard/u.xml'); x=sh('shell','cat','/sdcard/u.xml').stdout.decode()
        if '<node' in x: return re.findall(r'<node [^>]*>',x)
        time.sleep(1)
    return []
def tap(label):
    for n in nodes():
        if f'text="{label}"' in n or f'content-desc="{label}"' in n:
            a,b,c,d=map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())
            sh('shell','input','tap',str((a+c)//2),str((b+d)//2)); return True
    return False
log=open('out/log.txt','w')
shot('00_home')

def out(*a): print(*a,file=log,flush=True)
def scroll(): sh('shell','input','swipe','540','1700','540','900','400'); time.sleep(1.5)
def find(label,n=8):
    for _ in range(n):
        if tap(label): return True
        scroll()
    return False

def edge(up=True): sh('shell','input','swipe','14','1800' if up else '700','14','1000' if up else '1900','500'); time.sleep(1.5)
sh('install','-r','app3.apk'); sh('shell','am','start','-W','-n','com.andresp.aiultra/.MainActivity'); time.sleep(10)
out('touch',tap('TOUCH FLOW X/Y')); time.sleep(4)
for _ in range(10):
    ns=nodes()
    if any('text="Mira AWM"' in n for n in ns) and any('text="+5"' in n for n in ns): break
    edge()
out('+5',tap('+5')); time.sleep(2); shot('01_valores')
for _ in range(8): edge(False)
out('entrenar',tap('Entrenar')); time.sleep(2); edge(); shot('02_entrenar')
b=None
for n in nodes():
    if 'text="Tiro"' in n: b=int(re.search(r'bounds="\[\d+,(\d+)\]',n).group(1))
out('tiro y',b)
if b:
    for k in range(10):
        y=b-250; sh('shell','input','swipe','540',str(y),'540',str(y-(150+k*12)),'350'); time.sleep(.8)
        if k==5: shot('03_mitad')
time.sleep(2); shot('04_ronda')
for _ in range(5): edge(False)
out('volver',tap('Volver')); time.sleep(3)
out('panel',tap('Panel flotante')); time.sleep(5)
sh('shell','input','keyevent','HOME'); time.sleep(3)
sh('shell','input','tap','770','1478'); time.sleep(2); shot('05_sensi')
sh('shell','input','swipe','620','935','200','1300','700'); time.sleep(2); shot('06_movido')
sh('shell','input','swipe','250','1300','900','935','700'); time.sleep(2); sh('shell','input','tap','866','935'); time.sleep(2); shot('07_min')

P
pip install -q pillow --break-system-packages
python3 /tmp/t.py
adb logcat -d -b crash > out/crash.txt
adb logcat -d | grep -E "AndroidRuntime|ANR in" > out/runtime.txt
exit 0
