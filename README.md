# zetaOS vendor

Branding layer for LineageOS 18.1 on Galaxy A8 2018 (jackpotlte).

- Version string: `18.1-YYYYMMDD-UNOFFICIAL-zetaOS-jackpotlte`
- "Wersja zetaOS" label in About phone
- Gold default wallpaper
- ζ boot animation
- Gesture navigation by default
- Rounded screen corners

## Install

```bash
git clone -b claude/admiring-clarke-iaisi3 https://github.com/KubaCh7/zetaOS ~/zetaos/vendor/zetaos
```

Add this as the first inherit line in `device/samsung/jackpotlte/lineage_jackpotlte.mk`:

```make
$(call inherit-product, vendor/zetaos/config/zetaos.mk)
```

Then build:

```bash
source build/envsetup.sh && lunch lineage_jackpotlte-userdebug && mka bacon
```

## Look (from the mockup)

- Gold accent `#E9C987` (darker `#8A6420` on light theme)
- Dark theme by default
- Squircle icon shape (also quick settings tiles)
- Space Grotesk for headlines, Inter for body text (OFL, see `fonts/`)

## Kropla (ZetaDrop)

`packages/ZetaDrop`: a black drop that hangs from the top edge and grows
into a pill for charging, low battery and music. Its settings app is
"Kropla": color mode (gold / system / white), size, activities, preview.

It is part of the build (`PRODUCT_PACKAGES += ZetaDrop`). To try it without
reflashing, install the platform-signed test build over USB debugging:

```bash
adb install prebuilt/ZetaDrop.apk
```

This works only because the ROM uses the public AOSP test keys. With your
own release keys the prebuilt APK will not get its permissions.

## Ekran główny (ZetaHome)

`packages/ZetaHome`: home screen 1:1 with the mockup (glow background,
calendar card, 8 mockup icons, search pill, glass dock, app drawer on swipe up).
Try it without reflashing:

```bash
adb install prebuilt/ZetaHome.apk
adb shell cmd package set-home-activity com.zetaos.home/.HomeActivity
```

## Ikony: trzy wyglądy

Rysunki z `docs/mockups/ikony.html` (linia 1,75, zaokrąglone końce, półprzezroczyste wypełnienie).
Wygląd wybierasz w menu ekranu głównego (przytrzymaj puste miejsce): **Złote** (domyślny,
przezroczyste złoto na ciemnym kaflu), **Kolorowe** (biały glif na kolorowym kaflu z dwoma
odcieniami) i **Szkło** (przezroczysty kafel bez koloru nad tapetą). Glify dostają tylko aplikacje
systemu; aplikacje użytkownika zawsze zostają ze swoją ikoną. Te same rysunki są w kaflach panelu
ZetaDrop.

## Tapety (ZetaWalls)

`packages/ZetaWalls`: siatka tapet zetaOS (złota z ROM-u i 6 narysowanych w kodzie, bez grafik),
podgląd i ustawienie na ekranie głównym, blokady albo obu (`WallpaperManager`). Wejście: menu
„Tapeta” na ekranie głównym i Ustawienia zetaOS (Wyświetlacz). Podpis platformy, bez
`privileged`. Prosto do podglądu: `adb shell am start -n com.zetaos.walls/.WallsActivity --ei preview 3`.

## Własne aplikacje (ZetaApps)

`packages/ZetaApps`: Zegar, Galeria, Dyktafon, Kalendarz, Pliki, Muzyka, Przeglądarka, Kontakty, Telefon,
Wiadomości i Aparat w stylu zetaOS (jeden APK, jedenaście ikon w szufladzie).
Alarmy dzwonią też po restarcie telefonu. `./tools/install.sh` daje im uprawnienia (zdjęcia, mikrofon,
kontakty, kalendarz, SMS, kamera, wszystkie pliki). Telefon i Wiadomości nie zastępują systemowego
dialera i aplikacji SMS: dzwonią i wysyłają, a odbieranie zostaje po stronie Androida.

## Panel zetaOS zamiast panelu Androida

Pociągnięcie z całej górnej krawędzi otwiera panel zetaOS (14 kafli, karta muzyki, powiadomienia
z przesunięciem, akcjami i odpowiedzią). Panel Androida jest wtedy wyłączony przez
`StatusBarManager.disable`. Bezpiecznik: flaga znika sama, gdy ZetaDrop przestaje działać albo nie
ma nasłuchu powiadomień; przełącznik w Ustawieniach Kropli też ją zdejmuje.

## Łatki do cudzych aplikacji

`patches/Trebuchet`: szybsze rozpoznanie przytrzymania w ostatnich aplikacjach i wibracja.
`tools/apply_patches.sh` nakleja je na `packages/apps/Trebuchet` (`vendorsetup.sh` robi to przy
`source build/envsetup.sh`). Działa dopiero po pełnym buildzie i flashu.

## Ekran główny: dock, foldery, przenoszenie ikon

- **Menu:** przytrzymaj ikonę albo puste miejsce. Otwiera się szklana karta.
- **Przenoszenie:** przytrzymaj ikonę, a potem przesuń palec. Puść ją w dowolnym pustym miejscu siatki: stanie dokładnie tam. Przytrzymanie przy krawędzi
  ekranu przewraca stronę (także na nową, pustą).
- **Folder:** upuść ikonę na inną ikonę. Dotknięcie folderu otwiera kartę, nazwę można
  zmienić, przytrzymanie ikony w środku wyjmuje ją z folderu.
- **Dock:** przytrzymaj puste miejsce → „Włącz dock”. Pierwszy rząd ikon przechodzi do
  belki na dole; wyłączenie oddaje je na pierwszą stronę.

## Aplikacje bez flasha

Po `git pull` w Ubuntu (WSL), z telefonem pod USB:

```bash
./tools/install.sh
```

Instaluje `prebuilt/ZetaDrop.apk`, `prebuilt/ZetaHome.apk` i `prebuilt/ZetaWalls.apk`, daje ekranowi głównemu dostęp do
tapety (szkło) i włącza kropli nasłuch powiadomień. W PowerShell to samo robi `tools\install.ps1`.

APK buduje się bez drzewa Androida:

```bash
tools/setup.sh        # raz: pobiera narzędzia do tools/.cache
```

```bash
tools/build_apk.sh    # buduje wszystkie APK do prebuilt/
```

Numery wersji: manifest ma parzysty `versionCode` (tak buduje się ROM), a APK z `build_apk.sh`
ma numer o 1 niższy. Dzięki temu APK z adb wchodzi na starszy ROM, a nowy ROM po flashu
zawsze wygrywa z kopią zainstalowaną przez adb. Przy każdej zmianie aplikacji podnieś numer
w obu manifestach o 2.

`build_apk.sh` zapisuje też odcisk źródeł w `packages/<Nazwa>/assets/zeta_src.txt`. Trafia on
do APK i do ROM-u, a aplikacja podaje go w `dumpsys` (`zeta.src`). Smoke test porównuje go z repo
i mówi wprost, kiedy na telefonie jest inny kod niż ten, który testujesz. `tests/check.sh` nie
przejdzie, jeśli zmienisz źródła i nie przebudujesz APK albo nie podniesiesz numeru wersji.

## Testy

Bez telefonu (logika, render prawdziwych ekranów do PNG, autotest skryptów):

```bash
tests/jvm/setup.sh    # raz: około 330 MB do tests/.cache
```

```bash
tests/check.sh
```

Rendery do obejrzenia: `tests/out/render/index.html`.

Na telefonie (odblokowany, pod USB), z Ubuntu:

```bash
./tests/run_all.sh
```

Raport ze zrzutami ekranu: `tests/out/phone/report.html`. W PowerShell: `tests\run_all.ps1`.
Sam smoke test po flashu: `./tests/smoke.sh`.

Zestawy: `smoke`, `settings` (każda strona Ustawień), `home` (szuflada, szukanie, style ikon),
`drop` (głośność, ładowarka, powiadomienie, szybkie ustawienia), `perf` (zacinające się klatki).
Domyślnie idą wszystkie te. `./tests/run_all.sh monkey` puszcza losowe dotknięcia: małpa naprawdę
klika, więc może przełączyć Wi-Fi albo język.

Haki dla testów (stan jako linie `zeta.klucz=wartość`, bez treści powiadomień):

- `adb shell dumpsys activity com.zetaos.home/.HomeActivity --zeta`
- `adb shell dumpsys activity com.zetaos.drop/.DisplayActivity --zeta links`
- `adb shell dumpsys activity service com.zetaos.drop/.DropService`
- `adb shell am start -n com.zetaos.drop/.SystemSettingsActivity --es page display`
- `adb shell am broadcast -n com.zetaos.home/.HomeControl -a com.zetaos.home.action.OPTIONS --es icons glass`
- `adb shell am broadcast -n com.zetaos.home/.HomeControl -a com.zetaos.home.action.OPTIONS --ez dock true`
- `adb shell dumpsys activity service com.zetaos.drop/.DropService demo CALL` (także `qs open`, `qs close`,
  `blur off`, `blur auto`: panel bez rozmycia systemowego i z nim, do porównania płynności)

## Ważne przy pełnym buildzie

ZetaHome nie może być aplikacją uprzywilejowaną (`privileged: true`), dopóki repo nie ma białej
listy uprawnień: Lineage ją wymusza i system nie wystartuje. Pilnuje tego `tests/static/check.py`.

Skutek uboczny: Android nie daje wtedy pierwszeństwa filtrowi HOME, więc ZetaHome sam prosi o
rolę ekranu głównego przy pierwszym starcie (`FirstBoot`). Jeśli po czystym flashu pojawi się
pytanie o ekran główny, wybierz „zetaOS Home”.
