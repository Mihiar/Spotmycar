import subprocess as sp,time,re,os
P='app.spotmycar.android';os.makedirs('shots',exist_ok=True)
def a(*c): return sp.run(['adb',*c],capture_output=True,text=True).stdout
def sh(c): return a('shell',c)
def shot(n):
    open(f'shots/{n}.png','wb').write(sp.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout);print('shot',n,flush=True)
def dump():
    sh('uiautomator dump /sdcard/u.xml');return sh('cat /sdcard/u.xml')
def tap(t,wait=2,tries=4):
    for _ in range(tries):
        for m in re.finditer(r'<node [^>]*?>',dump()):
            n=m[0]
            if f'text="{t}"' in n or f'content-desc="{t}"' in n:
                x=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups()))
                sh(f'input tap {(x[0]+x[2])//2} {(x[1]+x[3])//2}');time.sleep(wait);return True
        time.sleep(1.5)
    print('ABSENT',t,re.findall(r'text="([^"]+)"',dump()),flush=True);shot('absent_'+re.sub(r'\W','_',t));return False
def swipe(): sh('input swipe 500 1700 500 500 300');time.sleep(1.5)
a('install','-r','app/build/outputs/apk/debug/app-debug.apk')
sh(f'cmd locale set-app-locales {P} --locales fr-FR')
for x in ('ACCESS_FINE_LOCATION','ACCESS_COARSE_LOCATION','ACCESS_BACKGROUND_LOCATION','POST_NOTIFICATIONS','BLUETOOTH_CONNECT','ACTIVITY_RECOGNITION'): sh(f'pm grant {P} android.permission.{x}')
sh('settings put secure location_mode 3');sh('settings put global heads_up_notifications_enabled 0')
a('emu','geo','fix','-6.8498','33.9716')
sh(f'am start -n {P}/.MainActivity');time.sleep(8);sh(f'am force-stop {P}');time.sleep(1)
sh(f'am start -n {P}/.MainActivity')
for i in range(4): time.sleep(.5);shot(f'00_splash_{i}')
time.sleep(4);shot('01_intro')
tap('Suivant');tap('Suivant');shot('02_intro3');tap('Commencer');time.sleep(1);shot('03_apres_intro')
for _ in range(5):
    if 'Park My Car' in dump(): break
    if not tap('Plus tard'): break
shot('04_accueil_vide')
tap('Réglages');shot('05_reglages');tap('Alertes');shot('06_alertes');tap('Retour')
tap('Historique');shot('07_historique_vide');tap('Ma voiture')
for i in range(6): a('emu','geo','fix','-6.8498','33.9716')
tap('Park My Car',wait=0);time.sleep(.8);shot('08_detection')
for i in range(10): a('emu','geo','fix','-6.8498','33.9716');time.sleep(1)
time.sleep(4);shot('09_localisee_ou_secours');t=dump();print(re.findall(r'text="([^"]+)"',t))
if 'Position incertaine' in t:
    ts=re.findall(r'text="([^"]+)"',t);tap(ts[2] if len(ts)>2 else 'x')
else:
    ts=re.findall(r'text="([^"]+)"',t);tap(ts[-1])
shot('10_reperes');tap('-2',wait=1);tap('C',wait=1);swipe();swipe();shot('10b_reperes_bas');ts=re.findall(r'text="([^"]+)"',dump());print(ts);tap(ts[-1]);shot('11_enregistree')
tap('Terminé') or tap('OK');shot('12_accueil_voiture');swipe();shot('12b_bas');sh('input swipe 500 500 500 1700 300');time.sleep(1)
tap('Park My Car');shot('13_remplacer');tap('Annuler')
for i in range(4): a('emu','geo','fix','-6.8515','33.9730');time.sleep(.5)
tap('Find My Car',wait=6)
for i in range(6): a('emu','geo','fix','-6.8515','33.9730');time.sleep(1)
shot('14_guidage');swipe();shot('14b_guidage_bas');sh('input swipe 500 500 500 1700 300')
for i in range(8): a('emu','geo','fix','-6.8498','33.9716');time.sleep(1)
shot('15_tout_pres');swipe();ts=re.findall(r'text="([^"]+)"',dump());print(ts)
for x in ts:
    if 'trouv' in x.lower(): tap(x);break
time.sleep(2);shot('16_trouvee');swipe();tap('Terminé');shot('17_accueil_dernier');tap('Historique');shot('18_historique');tap('Ma voiture')
sh('wm size 720x1280');sh('wm density 320');time.sleep(4);sh(f'am start -n {P}/.MainActivity');time.sleep(4);shot('20_petit_accueil')
sh('settings put system font_scale 1.3');time.sleep(4);shot('21_petit_grand_texte');sh('settings put system font_scale 1.0');time.sleep(2)
sh(f'cmd locale set-app-locales {P} --locales ar');time.sleep(4);shot('22_petit_arabe')
print(a('logcat','-d','-s','AndroidRuntime:E')[-3000:])
