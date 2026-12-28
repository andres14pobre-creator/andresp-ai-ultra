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
def texts(): return [t for n in nodes() for t in re.findall(r'(?:text|content-desc)="([^"]+)"',n)]
def dens(): return sh('shell','wm','density').stdout.decode().split('\n')
def tapany(*l):
    for x in l:
        if tap(x): return x
    return False
def until(label,n=8):
    for _ in range(n):
        if tap(label): return True
        edge()
    return False
APP='com.andresp.aiultra/.MainActivity'
sh('install','-r','app3.apk'); sh('shell','am','start','-W','-n',APP); time.sleep(8)
out('v3 touch',tap('TOUCH FLOW X/Y')); time.sleep(2); out('v3 armas',tap('Añadir perfiles por arma')); time.sleep(2)
out('update',sh('install','-r','app4.apk').stdout)
sh('shell','am','start','-W','-n',APP); time.sleep(8); tap('TOUCH FLOW X/Y'); time.sleep(3); tap('DPI'); time.sleep(2); shot('00b_sin_opciones')
sh('root'); time.sleep(6); sh('wait-for-device')
sh('shell','settings','put','global','development_settings_enabled','1')
out(sh('shell','pm disable com.android.settings/.development.DevelopmentSettingsDisabledActivity').stdout, sh('shell',"pm enable 'com.android.settings/com.android.settings.Settings$DevelopmentSettingsDashboardActivity'").stdout)
sh('shell','am','force-stop','com.android.settings'); sh('unroot'); time.sleep(6); sh('wait-for-device')
sh('shell','input','keyevent','HOME'); time.sleep(2)
sh('shell','am','start','-W','-n',APP); time.sleep(8)
out('touch',tap('TOUCH FLOW X/Y')); time.sleep(3); out('dpi',tap('DPI')); time.sleep(2); shot('01_dpi')
def fg(): return sh('shell','dumpsys activity activities | grep -m1 -i topResumed').stdout.decode().strip()
out('vincular',until('Vincular')); time.sleep(3); out('fg3',fg()); time.sleep(6); out('fg9',fg()); shot('02_dev')
if 'settings' not in fg():
    out('directo',sh('shell','am','start','-W','-a','android.settings.APPLICATION_DEVELOPMENT_SETTINGS').stdout); time.sleep(6); out(fg()); shot('02b')
r=False
for _ in range(14):
    if tap('Wireless debugging'): r=True; break
    sh('shell','input','swipe','540','1800','540','900','500'); time.sleep(1)
out('wd',r); time.sleep(3); shot('03_wd')
out(texts()[:25])
out('toggle',tapany('Use wireless debugging')); time.sleep(3)
out('allow',tapany('ALLOW','Allow')); time.sleep(4); shot('04_on')
out('pair',tap('Pair device with pairing code')); time.sleep(5); shot('05_code')
T=texts(); out(T)
code=next((t for t in T if re.fullmatch(r'\d{6}',t)),None); addr=next((t for t in T if re.fullmatch(r'[\d.]+:\d+',t)),None)
out('code',code,addr,'services',sh('shell','dumpsys activity services com.andresp.aiultra | grep -i Record').stdout)
time.sleep(5)
sh('shell','cmd','statusbar','expand-notifications'); time.sleep(3); shot('06_notif'); out(texts())
b=tapany('Escribir código','ESCRIBIR CÓDIGO'); out('escribir',b); time.sleep(2)
if b and code:
    sh('shell','input','text',code); time.sleep(1); shot('07_typed')
    out('send',tapany('Send','Enviar')); time.sleep(10); shot('08_result'); out(texts())
sh('shell','cmd','statusbar','collapse'); time.sleep(1)
sh('shell','am','start','-n',APP); time.sleep(4); shot('09_app'); out(texts())
if 'Aplicar' not in texts() and False: pass
out('dens0',dens())
out('+20',until('+20',4)); time.sleep(1); out('aplicar',until('Aplicar',4)); time.sleep(5); shot('10_aplicado'); out('dens1',dens())
time.sleep(20); shot('11_revertido'); out('dens2',dens())
for r in range(6):
    out('ciclo',r,until('+5',4)); time.sleep(.5); out('aplicar',until('Aplicar',4)); time.sleep(2.5)
    out('conservar',tap('Conservar')); time.sleep(1.5); out(dens())
time.sleep(17); shot('12_conservado'); out('dens3',dens())
out('guardar',[tap(t) for t in texts() if t.startswith('Guardar ')]); edge(); time.sleep(1); shot('12b_perfil')
for _ in range(4): edge(False)
out('orig',until('Volver a mi valor original',5)); time.sleep(6); shot('13_original'); out('dens4',dens())
sh('shell','am','force-stop','com.andresp.aiultra'); sh('shell','am','start','-W','-n',APP); time.sleep(7); tap('TOUCH FLOW X/Y'); time.sleep(3); tap('DPI'); time.sleep(2)
out('reconectar',until('Conectar',4)); time.sleep(8); shot('14_reconectado'); out('rec',[t for t in texts() if 'onectado' in t or 'dpi)' in t])

P
pip install -q pillow --break-system-packages
python3 /tmp/t.py
adb logcat -d -b crash > out/crash.txt
adb logcat -d | grep -E "START u0|DevSettings|Development|FATAL|ANR in|andresp|Adb|adbd|System.err" > out/runtime.txt
exit 0
