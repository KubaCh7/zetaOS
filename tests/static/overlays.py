#!/usr/bin/env python3
"""Sprawdza overlaye zasobow ze zrodlami LineageOS 18.1. Uzycie: python3 tests/static/overlays.py

Overlay nadpisuje zasob po nazwie. Literowka w nazwie to dla frameworka blad pelnego builda
(kilka godzin), a dla SystemUI czy Ustawien zmiana, ktora po cichu nic nie robi. Ta kontrola
pobiera pliki zasobow nakladanego pakietu (raz, do tools/.cache/lineage) i pilnuje, zeby:
- kazda nadpisywana wartosc (color, dimen, bool, integer, string, style...) istniala w pakiecie
  pod ta sama nazwa i typem,
- kazdy nadpisywany plik (drawable, layout, color...) istnial w pakiecie pod ta sama nazwa,
- odwolania @typ/nazwa w naszych plikach wskazywaly na cos, co istnieje.
Nowa nazwe wolno dodac tylko swiadomie: z przedrostkiem zeta_ (i nie we frameworku).
Bez sieci i bez pamieci podrecznej kontrola jest pomijana, nie oblewa.
"""
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
CACHE = os.path.join(ROOT, 'tools', '.cache', 'lineage')
RAW = 'https://raw.githubusercontent.com/LineageOS/%s/lineage-18.1/%s'

# katalog overlayu w repo -> (repozytorium Lineage, katalog res w nim, czy nowa nazwa to blad builda)
TARGETS = [
    ('overlay/frameworks/base/core/res/res', 'android_frameworks_base', 'core/res/res', True),
    ('overlay/frameworks/base/packages/SystemUI/res-keyguard', 'android_frameworks_base', 'packages/SystemUI/res-keyguard', False),
    ('overlay/frameworks/base/packages/SystemUI/res', 'android_frameworks_base', 'packages/SystemUI/res', False),
    ('overlay/frameworks/base/packages/SettingsLib/res', 'android_frameworks_base', 'packages/SettingsLib/res', False),
    ('overlay/packages/apps/Settings/res', 'android_packages_apps_Settings', 'res', False),
    ('overlay/packages/apps/LineageParts/res', 'android_packages_apps_LineageParts', 'res', False),
    ('overlay/packages/apps/Trebuchet/quickstep/res', 'android_packages_apps_Trebuchet', 'quickstep/res', False),
    ('overlay/packages/apps/Trebuchet/res', 'android_packages_apps_Trebuchet', 'res', False),
    ('overlay/packages/apps/Messaging/res', 'android_packages_apps_Messaging', 'res', False),
    ('overlay/packages/apps/Contacts/res', 'android_packages_apps_Contacts', 'res', False),
    ('overlay/packages/apps/DeskClock/res', 'android_packages_apps_DeskClock', 'res', False),
    ('overlay/packages/apps/Eleven/res', 'android_packages_apps_Eleven', 'res', False),
    ('overlay/packages/apps/Recorder/app/src/main/res', 'android_packages_apps_Recorder', 'app/src/main/res', False),
    ('overlay/packages/apps/Jelly/app/src/main/res', 'android_packages_apps_Jelly', 'app/src/main/res', False),
    ('overlay/packages/inputmethods/LatinIME/java/res', 'android_packages_inputmethods_LatinIME', 'java/res', False),
    ('overlay/lineage-sdk/lineage/res/res', 'android_lineage-sdk', 'lineage/res/res', True),
    ('overlays/ZetaGoldAccent/res', 'android_frameworks_base', 'core/res/res', True),
]
# Pliki values, w ktorych pakiety trzymaja definicje (nie da sie wylistowac katalogu bez API).
VALUES = ['config.xml', 'dimens.xml', 'colors.xml', 'strings.xml', 'styles.xml', 'bools.xml', 'integers.xml',
          'arrays.xml', 'attrs.xml', 'themes.xml', 'ids.xml', 'donottranslate.xml', 'symbols.xml',
          'colors_device_defaults.xml', 'colors_material.xml', 'dimens_material.xml', 'styles_device_defaults.xml',
          'styles_material.xml', 'themes_device_defaults.xml', 'themes_material.xml', 'colors_holo.xml',
          'lineage_config.xml', 'lineage_colors.xml', 'lineage_dimens.xml', 'lineage_strings.xml', 'lineage_styles.xml',
          'lineage_arrays.xml', 'lineage_symbols.xml', 'cm_strings.xml', 'themes_device_defaults_lineage.xml',
          'colors-themes.xml', 'styles_preference.xml', 'themes_suw.xml', 'keyboard-themes.xml', 'colors-lxx-dark.xml',
          'themes-lxx-dark.xml', 'themes-common.xml', 'config-common.xml', 'keyboard-icons-lxx-dark.xml']
VALUE_TAGS = {'color': 'color', 'dimen': 'dimen', 'bool': 'bool', 'integer': 'integer', 'string': 'string',
              'style': 'style', 'fraction': 'fraction', 'integer-array': 'array', 'string-array': 'array',
              'array': 'array', 'drawable': 'drawable', 'plurals': 'plurals'}
# te same pliki pod roznymi kwalifikatorami: gdzie szukac pliku bazowego
DIRS = {'drawable': ['drawable', 'drawable-nodpi', 'drawable-xxhdpi', 'drawable-xhdpi', 'drawable-anydpi', 'drawable-hdpi', 'drawable-mdpi', 'drawable-v26'],
        'layout': ['layout'], 'color': ['color'], 'anim': ['anim'], 'interpolator': ['interpolator'],
        'xml': ['xml'], 'raw': ['raw'], 'mipmap': ['mipmap-anydpi-v26', 'mipmap-xxhdpi', 'mipmap-hdpi']}

bad, offline = [], []


def check(name, ok, detail=''):
    print('  %s  %s%s' % ('PASS' if ok else 'FAIL', name, '' if ok or not detail else '  (' + detail + ')'))
    if not ok:
        bad.append(name)


def fetch(repo, path, head=False):
    """Zwraca sciezke pliku w pamieci podrecznej, '' gdy pliku nie ma w zrodlach, None gdy brak sieci."""
    local = os.path.join(CACHE, repo, path)
    if os.path.exists(local):
        return local
    if os.path.exists(local + '.404'):
        return ''
    os.makedirs(os.path.dirname(local), exist_ok=True)
    cmd = ['curl', '-sSL', '--max-time', '40', '--retry', '2', '-o', local + '.part', '-w', '%{http_code}',
           RAW % (repo, path)]
    if head:
        cmd[1:1] = ['-r', '0-0']
    try:
        r = subprocess.run(cmd, capture_output=True, text=True, timeout=120)
    except (OSError, subprocess.TimeoutExpired):
        return None
    code = r.stdout.strip()[-3:]
    if code in ('200', '206'):
        os.replace(local + '.part', local)
        return local
    if os.path.exists(local + '.part'):
        os.remove(local + '.part')
    if code == '404':
        open(local + '.404', 'w').close()
        return ''
    return None


def base_values(repo, res, qualifier):
    """(typ, nazwa) zdefiniowane w plikach values pakietu; None gdy nie da sie pobrac."""
    out = set()
    got = False
    for f in VALUES:
        p = fetch(repo, '%s/%s/%s' % (res, qualifier, f))
        if p is None:
            return None
        if not p:
            continue
        got = True
        try:
            root = ET.parse(p).getroot()
        except ET.ParseError:
            continue
        for el in root.iter():
            n = el.get('name')
            if not n:
                continue
            if el.tag == 'java-symbol' or el.tag == 'public':
                out.add((el.get('type', ''), n))
            elif el.tag == 'item' and el.get('type'):
                out.add((el.get('type'), n))
            elif el.tag in VALUE_TAGS:
                out.add((VALUE_TAGS[el.tag], n))
    return out if got else set()


_fw_attrs = []


def framework_attrs():
    """Nazwy atrybutow motywu z attrs.xml frameworka; None bez sieci."""
    if not _fw_attrs:
        p = fetch('android_frameworks_base', 'core/res/res/values/attrs.xml')
        if not p:
            return None
        _fw_attrs.append({el.get('name') for el in ET.parse(p).getroot().iter('attr') if el.get('name')})
    return _fw_attrs[0]


def base_file(repo, res, kind, name):
    """True gdy pakiet ma plik zasobu tego rodzaju i nazwy, None bez sieci."""
    for d in DIRS.get(kind, [kind]):
        for ext in ('.xml', '.png', '.9.png', '.webp'):
            p = fetch(repo, '%s/%s/%s%s' % (res, d, name, ext), head=not ext == '.xml')
            if p is None:
                return None
            if p:
                return True
    return False


def run():
    for odir, repo, res, strict in TARGETS:
        top = os.path.join(ROOT, odir)
        if not os.path.isdir(top):
            continue
        values_cache = {}
        own, wanted, files, refs, attrs = set(), [], [], [], []
        for sub in sorted(os.listdir(top)):
            kind = sub.split('-')[0]
            for f in sorted(os.listdir(os.path.join(top, sub))):
                rel = '%s/%s/%s' % (odir, sub, f)
                path = os.path.join(top, sub, f)
                text = open(path, 'rb').read()
                if f.endswith('.xml'):
                    for m in re.finditer(rb'"\?(android:)?attr/([A-Za-z0-9_]+)"', text):
                        # w pakiecie innym niz framework ?attr/x to atrybut biblioteki, nie Androida
                        if m.group(1) or repo == 'android_frameworks_base' and res == 'core/res/res':
                            attrs.append((rel, m.group(2).decode()))
                    for m in re.finditer(rb'"@(\*?android:)?(color|dimen|drawable|bool|integer|string|style|layout|anim|interpolator|id|attr|fraction|array)/([A-Za-z0-9_.]+)"', text):
                        if not m.group(1):
                            refs.append((rel, m.group(2).decode(), m.group(3).decode().replace('.', '_')))
                if kind == 'values':
                    for el in ET.parse(path).getroot().iter():
                        n = el.get('name')
                        typ = el.get('type') if el.tag == 'item' else VALUE_TAGS.get(el.tag)
                        if n and typ and el.tag != 'item' or (el.tag == 'item' and el.get('type') and n):
                            own.add((typ, n.replace('.', '_')))
                            wanted.append((rel, sub, typ, n))
                else:
                    name = f.split('.')[0]
                    own.add((kind, name))
                    files.append((rel, kind, name))
        for rel, sub, typ, n in wanted:
            if n.startswith('zeta_'):
                check('%s: %s/%s jest nowym zasobem zetaOS' % (rel, typ, n), not strict,
                      'framework nie przyjmuje nowych nazw w overlayu')
                continue
            for q in ('values', sub):
                if q not in values_cache:
                    values_cache[q] = base_values(repo, res, q)
            if values_cache['values'] is None:
                offline.append(rel)
                continue
            known = values_cache['values'] | (values_cache.get(sub) or set())
            norm = {(t, x.replace('.', '_')) for t, x in known}
            check('%s: %s/%s istnieje w %s' % (rel, typ, n, repo.replace('android_', '')),
                  (typ, n.replace('.', '_')) in norm,
                  'nie znalazlem takiej nazwy w zrodlach Lineage 18.1 (literowka? inny pakiet?)')
        for rel, kind, name in files:
            if name.startswith('zeta_'):
                check('%s jest nowym plikiem zetaOS' % rel, not strict, 'framework nie przyjmuje nowych plikow')
                continue
            ok = base_file(repo, res, kind, name)
            if ok is None:
                offline.append(rel)
                continue
            check('%s: plik %s/%s istnieje w %s' % (rel, kind, name, repo.replace('android_', '')), ok,
                  'pakiet nie ma takiego pliku: overlay nic nie zastapi')
        for rel, typ, name in sorted(set(refs)):
            if (typ, name) in own or typ in ('id', 'attr'):
                continue
            if 'values' not in values_cache:
                values_cache['values'] = base_values(repo, res, 'values')
            if values_cache['values'] is None:
                offline.append(rel)
                continue
            norm = {(t, x.replace('.', '_')) for t, x in values_cache['values']}
            ok = (typ, name) in norm or (typ == 'drawable' and ('color', name) in norm)
            if not ok and typ in DIRS:
                ok = base_file(repo, res, typ, name)
                if ok is None:
                    offline.append(rel)
                    continue
            check('%s: odwolanie @%s/%s wskazuje na istniejacy zasob' % (rel, typ, name), ok,
                  'takiego zasobu nie ma ani w pakiecie, ani w overlayu')
        if attrs:
            fw = framework_attrs()
            for rel, name in sorted(set(attrs)):
                if fw is None:
                    offline.append(rel)
                    continue
                check('%s: atrybut motywu ?attr/%s istnieje w Androidzie 11' % (rel, name), name in fw,
                      'framework nie ma takiego atrybutu')


run()
print()
if offline and not bad:
    print('Overlaye: POMINIETE dla %d plikow (brak sieci i pamieci podrecznej zrodel Lineage).' % len(set(offline)))
    sys.exit(0)
if bad:
    print('Overlaye: nie przeszlo %d' % len(bad))
    sys.exit(1)
print('Overlaye: wszystkie nazwy istnieja w zrodlach LineageOS 18.1')
