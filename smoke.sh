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
# datos en v1: perfil propio
out('v1 touch',tap('TOUCH FLOW X/Y')); time.sleep(3)
out('v1 HS',tap('HS')); time.sleep(1); tap('+10'); time.sleep(1); out('v1 guardar',find('Guardar',3)); time.sleep(2); shot('01_v1')
out('update',sh('install','-r','app3.apk').stdout)
sh('shell','am','start','-W','-n','com.andresp.aiultra/.MainActivity'); time.sleep(10); shot('02_v3_home')
out('touch',tap('TOUCH FLOW X/Y')); time.sleep(4); shot('03_tune')
out('armas',tap('Añadir perfiles por arma')); time.sleep(2); out('fusil',tap('FUSIL')); time.sleep(2); shot('04_armas')
for _ in range(9):
    if any('text="Mira AWM"' in n for n in nodes()): break
    scroll()
out('+5',tap('+5')); time.sleep(2); shot('05_valores')
for _ in range(12): sh('shell','input','swipe','540','700','540','2000','200')
time.sleep(1); out('entrenar',tap('Entrenar')); time.sleep(3); shot('06_entrenar')
b=None
for n in nodes():
    if 'text="Tiro"' in n: b=int(re.search(r'bounds="\[\d+,(\d+)\]',n).group(1))
out('tiro y',b)
if b:
    for k in range(10):
        y=b-300; sh('shell','input','swipe','540',str(y),'540',str(y-(120+k*12)),'350'); time.sleep(.7)
        if k==4: shot('07_mitad')
time.sleep(2); shot('08_ronda')
tap('Volver'); time.sleep(3)
out('panel',tap('Panel flotante')); time.sleep(5)
sh('shell','input','keyevent','HOME'); time.sleep(3); shot('10_panel')
from PIL import Image
w,h=Image.open('out/10_panel.png').size; out('size',w,h)

P
pip install -q pillow --break-system-packages
python3 /tmp/t.py
adb logcat -d -b crash > out/crash.txt
adb logcat -d | grep -E "AndroidRuntime|ANR in" > out/runtime.txt
exit 0
