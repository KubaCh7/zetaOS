#!/usr/bin/env python3
"""Kontrole repo, ktore nie potrzebuja telefonu ani Androida. Uzycie: python3 tests/static/check.py

Kazda pilnuje bledu, ktory juz raz sie zdarzyl albo kosztowalby pelny build:
- dwie kopie Glass.java musza byc takie same,
- aplikacja uprzywilejowana nie moze prosic o uprawnienie spoza bialej listy (petla startu),
- numery wersji: manifest parzysty, APK w prebuilt o 1 nizszy, obie aplikacje rowno,
- APK w prebuilt musi byc zbudowany z obecnych zrodel, a zmiana zrodel musi podbic wersje
  (inaczej telefon dostaje stary kod albo instalacja nic nie zmienia),
- pliki XML overlayow i manifestow musza sie parsowac,
- skrypty .ps1 tylko w ASCII (PowerShell 5.1 czyta je w kodowaniu Windows),
- skrypty .sh z koncami linii LF.
"""
import os, re, subprocess, sys
import xml.etree.ElementTree as ET

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
bad = []

def check(name, ok, detail=''):
    print('  %s  %s%s' % ('PASS' if ok else 'FAIL', name, '' if ok or not detail else '  (' + detail + ')'))
    if not ok:
        bad.append(name)

def read(rel):
    with open(os.path.join(ROOT, rel), encoding='utf-8') as f:
        return f.read()

# 1. Glass.java: jedna tresc w dwoch pakietach
home = read('packages/ZetaHome/src/com/zetaos/home/Glass.java')
drop = read('packages/ZetaDrop/src/com/zetaos/drop/Glass.java')
check('obie kopie Glass.java sa takie same',
      home.replace('package com.zetaos.home;', '', 1) == drop.replace('package com.zetaos.drop;', '', 1))
apps = read('packages/ZetaApps/src/com/zetaos/apps/Glass.java')
check('Glass.java w ZetaApps jest taki sam jak w ZetaDrop',
      apps.replace('package com.zetaos.apps;', '', 1) == drop.replace('package com.zetaos.drop;', '', 1))

# 2. Uprzywilejowane aplikacje a biala lista uprawnien
# Uprawnienia systemowe z flaga "privileged" w Androidzie 11, o ktore prosza nasze aplikacje.
PRIVILEGED = {
    'READ_WALLPAPER_INTERNAL', 'WRITE_SECURE_SETTINGS', 'MEDIA_CONTENT_CONTROL', 'MODIFY_DAY_NIGHT_MODE',
    'TETHER_PRIVILEGED', 'CAPTURE_VIDEO_OUTPUT', 'DELETE_PACKAGES', 'INSTALL_PACKAGES', 'READ_LOGS',
    'CHANGE_CONFIGURATION', 'DEVICE_POWER', 'CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS', 'STATUS_BAR',
    'MANAGE_USERS', 'INTERACT_ACROSS_USERS', 'PACKAGE_USAGE_STATS', 'REAL_GET_TASKS', 'START_TASKS_FROM_RECENTS',
}
whitelist = ''
for dirpath, _, files in os.walk(os.path.join(ROOT, 'permissions')):
    for f in files:
        if f.startswith('privapp-permissions'):
            whitelist += read(os.path.relpath(os.path.join(dirpath, f), ROOT))
for app in sorted(os.listdir(os.path.join(ROOT, 'packages'))):
    bp = read('packages/%s/Android.bp' % app)
    manifest = read('packages/%s/AndroidManifest.xml' % app)
    # komentarze nie licza sie jako ustawienie
    code = re.sub(r'//.*', '', bp)
    if re.search(r'privileged:\s*true', code):
        asked = set(re.findall(r'android\.permission\.([A-Z_]+)', manifest)) & PRIVILEGED
        missing = sorted(p for p in asked if ('android.permission.' + p) not in whitelist)
        check('%s (uprzywilejowana): uprawnienia sa na bialej liscie' % app, not missing, ', '.join(missing))
    else:
        check('%s nie jest uprzywilejowana (uprawnienia z podpisu)' % app, True)

# 3. Numery wersji
codes = {}
for app in ('ZetaHome', 'ZetaDrop', 'ZetaWalls', 'ZetaApps'):
    m = re.search(r'android:versionCode="(\d+)"', read('packages/%s/AndroidManifest.xml' % app))
    codes[app] = int(m.group(1)) if m else -1
    check('%s: versionCode w manifescie jest parzysty (%d)' % (app, codes[app]), codes[app] > 0 and codes[app] % 2 == 0)
check('wszystkie aplikacje maja ten sam versionCode', codes['ZetaHome'] == codes['ZetaDrop'] == codes['ZetaWalls'] == codes['ZetaApps'])
aapt2 = os.path.join(ROOT, 'tools', '.cache', 'bt30', 'aapt2')
if os.path.exists(aapt2):
    for app in ('ZetaHome', 'ZetaDrop', 'ZetaWalls', 'ZetaApps'):
        out = subprocess.run([aapt2, 'dump', 'badging', os.path.join(ROOT, 'prebuilt', app + '.apk')],
                             capture_output=True, text=True).stdout
        m = re.search(r"versionCode='(\d+)'", out)
        got = int(m.group(1)) if m else -1
        check('prebuilt/%s.apk ma versionCode o 1 nizszy niz manifest (%d)' % (app, got), got == codes[app] - 1)
else:
    print('  SKIP  wersja APK w prebuilt (brak tools/.cache, uruchom tools/setup.sh)')

# 3b. Odcisk zrodel: plik w assets, APK w prebuilt i zrodla musza mowic to samo.
sys.path.insert(0, os.path.join(ROOT, 'tools'))
import zipfile
from srchash import srchash, NAME as SRC_NAME

def git_head(rel):
    r = subprocess.run(['git', '-C', ROOT, 'show', 'HEAD:' + rel], capture_output=True, text=True)
    return r.stdout if r.returncode == 0 else None

for app in ('ZetaHome', 'ZetaDrop', 'ZetaWalls', 'ZetaApps'):
    want = srchash(os.path.join(ROOT, 'packages', app))
    rel = 'packages/%s/assets/%s' % (app, SRC_NAME)
    have = read(rel).strip() if os.path.exists(os.path.join(ROOT, rel)) else ''
    check('%s: odcisk zrodel w assets jest aktualny' % app, have == want, 'uruchom tools/build_apk.sh all')
    try:
        with zipfile.ZipFile(os.path.join(ROOT, 'prebuilt', app + '.apk')) as z:
            inapk = z.read('assets/' + SRC_NAME).decode('ascii', 'replace').strip()
    except (KeyError, OSError, zipfile.BadZipFile):
        inapk = ''
    check('prebuilt/%s.apk jest zbudowany z obecnych zrodel' % app, inapk == want,
          'uruchom tools/build_apk.sh all')
    # Zrodla inne niz w ostatnim commicie: numer wersji musi byc wyzszy, bo telefon z poprzednia
    # wersja z ROM-u odrzuci APK o tym samym numerze, a instalacja powie tylko "pomijam".
    old_hash, old_manifest = git_head(rel), git_head('packages/%s/AndroidManifest.xml' % app)
    if old_hash is not None and old_manifest is not None and old_hash.strip() != want:
        m = re.search(r'android:versionCode="(\d+)"', old_manifest)
        old_code = int(m.group(1)) if m else -1
        check('%s: zrodla zmienione od ostatniego commita, wiec versionCode jest wyzszy (%d -> %d)'
              % (app, old_code, codes[app]), codes[app] > old_code, 'podbij versionCode o 2 w obu manifestach')

# 3c. Lapki do cudzych aplikacji (patches/<Aplikacja>/*.patch): to diff, ktory dotyka jednego pliku z tej aplikacji
pdir = os.path.join(ROOT, 'patches')
bad_patch = []
if os.path.isdir(pdir):
    for app in sorted(os.listdir(pdir)):
        for f in sorted(os.listdir(os.path.join(pdir, app))):
            if not f.endswith('.patch'):
                continue
            body = read('patches/%s/%s' % (app, f))
            if not body.startswith('diff --git ') or '\n@@ ' not in body or '\r' in body:
                bad_patch.append('%s/%s' % (app, f))
check('lapki w patches/ sa poprawnymi diffami (LF)', not bad_patch, ', '.join(bad_patch))
check('tools/apply_patches.sh istnieje', os.path.exists(os.path.join(ROOT, 'tools', 'apply_patches.sh')))

# 4. XML: overlaye, manifesty, zasoby
broken = []
for top in ('overlay', 'overlays', 'packages', 'permissions', 'fonts'):
    for dirpath, _, files in os.walk(os.path.join(ROOT, top)):
        for f in files:
            if f.endswith('.xml'):
                p = os.path.join(dirpath, f)
                try:
                    ET.parse(p)
                except ET.ParseError as e:
                    broken.append('%s: %s' % (os.path.relpath(p, ROOT), e))
check('pliki XML sa poprawne', not broken, '; '.join(broken[:3]))

# 5. Skrypty
nonascii, crlf = [], []
for top in ('tools', 'tests'):
    for dirpath, dirs, files in os.walk(os.path.join(ROOT, top)):
        dirs[:] = [d for d in dirs if d not in ('.cache', 'out')]
        for f in files:
            p = os.path.join(dirpath, f)
            data = open(p, 'rb').read()
            if f.endswith('.ps1') and any(b > 127 for b in data):
                nonascii.append(os.path.relpath(p, ROOT))
            if f.endswith('.sh') and b'\r' in data:
                crlf.append(os.path.relpath(p, ROOT))
check('skrypty .ps1 sa w czystym ASCII', not nonascii, ', '.join(nonascii))
# Windows PowerShell 5.1 gubi podwojne cudzyslowy w argumentach programow: komenda dla telefonu
# rozpada sie wtedy na potok i skrypt wisi. W liniach z adb wolno uzywac tylko pojedynczych.
quoted = []
for top in ('tools', 'tests'):
    for dirpath, dirs, files in os.walk(os.path.join(ROOT, top)):
        dirs[:] = [d for d in dirs if d not in ('.cache', 'out')]
        for f in files:
            if not f.endswith('.ps1'):
                continue
            rel = os.path.relpath(os.path.join(dirpath, f), ROOT)
            for n, line in enumerate(read(rel).splitlines(), 1):
                code = line.split('#', 1)[0]
                if re.search(r'&\s*adb\b', code) and ('""' in code or '`"' in code or '\\"' in code):
                    quoted.append('%s:%d' % (rel, n))
check('skrypty .ps1 nie daja adb podwojnych cudzyslowow', not quoted, ', '.join(quoted))
check('skrypty .sh maja konce linii LF', not crlf, ', '.join(crlf))
# echo w sh (dash) zamienia \\t, \\v, \\r na znaki sterujace: sciezka Windows wychodzi jako smieci.
echoed = []
for top in ('tools', 'tests'):
    for dirpath, dirs, files in os.walk(os.path.join(ROOT, top)):
        dirs[:] = [d for d in dirs if d not in ('.cache', 'out')]
        for f in files:
            if f.endswith('.sh'):
                rel = os.path.relpath(os.path.join(dirpath, f), ROOT)
                for n, line in enumerate(read(rel).splitlines(), 1):
                    if re.search(r'\becho\b.*\$\(apath\b', line.split('#', 1)[0]):
                        echoed.append('%s:%d' % (rel, n))
check('sciezki Windows sa wypisywane przez printf, nie echo', not echoed, ', '.join(echoed))

# 6. Nic prywatnego w repo: numery IMEI i seryjne nie maja prawa sie tu znalezc
leaks = []
for dirpath, dirs, files in os.walk(ROOT):
    dirs[:] = [d for d in dirs if d not in ('.git', '.cache', 'out')]
    for f in files:
        if not f.endswith(('.java', '.xml', '.sh', '.ps1', '.py', '.md', '.mk', '.bp', '.txt')):
            continue
        p = os.path.join(dirpath, f)
        try:
            text = open(p, encoding='utf-8').read()
        except (UnicodeDecodeError, OSError):
            continue
        if re.search(r'(?<!\d)\d{15}(?!\d)', text):
            leaks.append(os.path.relpath(p, ROOT))
check('w repo nie ma 15-cyfrowych numerow (IMEI)', not leaks, ', '.join(leaks[:3]))

print()
if bad:
    print('Nie przeszlo: %d' % len(bad))
    sys.exit(1)
print('Kontrole repo: wszystko w porzadku')
