#!/bin/sh
# Smoke test po flashu albo po instalacji APK. Uzycie: ./tests/smoke.sh
exec "$(dirname "$0")/run_all.sh" smoke
