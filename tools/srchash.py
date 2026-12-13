#!/usr/bin/env python3
"""Odcisk zrodel aplikacji: src, res, assets i manifest. Uzycie: python3 tools/srchash.py packages/ZetaHome

tools/build_apk.sh zapisuje go w packages/<Nazwa>/assets/zeta_src.txt, wiec trafia i do APK,
i do ROM-u. Aplikacja podaje go w dumpsys (zeta.src=...), a testy na telefonie porownuja go
z repo. Tak wychodzi na jaw, ze na telefonie jest inny kod niz ten, ktory testujemy.
"""
import hashlib
import os
import sys

NAME = 'zeta_src.txt'


def srchash(app):
    files = ['AndroidManifest.xml']
    for top in ('src', 'res', 'assets'):
        for dirpath, _, names in os.walk(os.path.join(app, top)):
            for n in names:
                rel = os.path.relpath(os.path.join(dirpath, n), app).replace(os.sep, '/')
                if rel != 'assets/' + NAME:
                    files.append(rel)
    h = hashlib.sha256()
    for rel in sorted(files):
        with open(os.path.join(app, rel), 'rb') as f:
            # konce linii nie maja znaczenia: ten sam kod w klonie z CRLF ma dac ten sam odcisk
            data = f.read().replace(b'\r\n', b'\n')
        h.update(rel.encode('utf-8') + b'\0' + hashlib.sha256(data).digest())
    return h.hexdigest()[:16]


if __name__ == '__main__':
    if len(sys.argv) != 2 or not os.path.isfile(os.path.join(sys.argv[1], 'AndroidManifest.xml')):
        sys.exit('Uzycie: srchash.py packages/<Nazwa>')
    print(srchash(sys.argv[1]))
