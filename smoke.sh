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
mods=['ANDRES AI','GAMING CONTROL','TOUCH FLOW X/Y','GAME PROFILES','PERFORMANCE MONITOR','ANDROID PRO','HACK LAB','SYSTEM CLEANER','IMAGE STUDIO','SETTINGS']
extra={'HACK LAB':['Ejecutar JavaScript','Analizar','Analizar esta app'],'ANDROID PRO':['ADB'],'ANDRES AI':['Tengo bajones de FPS'],'TOUCH FLOW X/Y':['Comparar']}
for i,m in enumerate(mods,1):
    ok=tap(m); time.sleep(4); shot(f'{i:02d}_{m.split()[0]}_{i}')
    pid=sh('shell','pidof','com.andresp.aiultra').stdout.decode().strip()
    print(m,'tap',ok,'pid',pid,file=log,flush=True)
    for k,e in enumerate(extra.get(m,[])):
        r=tap(e); time.sleep(4); shot(f'{i:02d}_{i}_extra{k}'); print('  ',e,r,file=log,flush=True)
    b=tap('Volver'); time.sleep(3); print('   volver',b,file=log,flush=True)
print('panel',tap('Panel flotante'),file=log); time.sleep(5); shot('20_panel')
sh('shell','input','keyevent','HOME'); time.sleep(3); shot('21_panel_fuera')
print('min',tap('Minimizar'),file=log); time.sleep(3); shot('22_minimizado')
print('pid final',sh('shell','pidof','com.andresp.aiultra').stdout.decode(),file=log)
P
python3 /tmp/t.py
adb logcat -d -b crash > out/crash.txt
adb logcat -d | grep -E "AndroidRuntime|ANR in" > out/runtime.txt
exit 0
