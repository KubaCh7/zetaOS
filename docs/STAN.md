# zetaOS: stan projektu (dla nowej sesji)

Przeczytaj najpierw ten plik, potem `docs/NOTATKI.md` (co dalej) i `README.md` (komendy).
Stan na 14.12.2026, commit z tym plikiem na gałęzi `claude/admiring-clarke-iaisi3`.

## Co to jest

ROM dla Samsunga Galaxy A8 2018 (SM-A530F, jackpotlte, Exynos 7885, Mali-G71 MP2, 1080x2220,
gęstość 420) na LineageOS 18.1 (Android 11, API 30). Wygląd: czarno-złoty „liquid glass”.
Repo w drzewie Androida użytkownika leży jako `~/zetaos/vendor/zetaos` (WSL2, Ubuntu 20.04).

- `packages/ZetaHome`: ekran główny (szuflada, foldery, dock, przeciąganie, tryb edycji,
  4 style ikon, zamykanie apki do ikony gestem w górę).
- `packages/ZetaDrop`: kropla u góry ekranu (powiadomienia, głośność, ładowanie, muzyka,
  połączenia), panel szybkich ustawień z kropli, strony Ustawień zetaOS.
- `overlay/`, `overlays/`: wygląd Androida (framework, SystemUI, Ustawienia, klawiatura,
  Trebuchet). Wymaga pełnego builda.
- `packages/ZetaWalls`: aplikacja Tapety (siatka 7 tapet, podgląd, ustaw na głównym/blokady/oba).
- `config/zetaos.mk`: konfiguracja ROM-u.

## Stan na telefonie (ostatni przebieg testów)

- ROM z Etapem 5 (overlaye) wgrany, zbudowany 13.12.2026 20:38. Aplikacje z adb: wersja 119.
- `./tests/run_all.sh`: 102 PASS, 3 FAIL. Wszystko działa, w tym przeciąganie ikon prawdziwym
  gestem. FAIL-e to tylko licznik klatek: strony 16%, szuflada ~85%, panel ~76% (próg 10%).
  Etapy klatki wskazują na limit GPU (~45 kl./s, równo); użytkownik mówi, że na oko płynnie.
  Decyzja: progów nie ruszać, nie zgadywać dalej bez zapisu pracy GPU.

## Zasady pracy (ważne)

- Odpowiadaj po polsku, krótko, bez myślników „—”. Mów wprost, czego nie da się zrobić.
- Bez agentów i workflow: trzy razy zjadły cały limit użytkownika i nic nie oddały.
- Commity i push na `claude/admiring-clarke-iaisi3`. Bez PR, chyba że użytkownik poprosi.
- Każda zmiana w aplikacji: `versionCode` +2 w OBU manifestach (parzysty), potem
  `tools/build_apk.sh all` (zapisuje APK z numerem o 1 niższym i odcisk źródeł w `assets/`),
  potem `tests/check.sh` (musi być „WSZYSTKO PRZESZLO”), dopiero commit.
- ZetaHome NIE może być `privileged: true` (pętla startu przez białą listę uprawnień).
- Każda zmiana w `overlay/` przechodzi przez `tests/static/overlays.py` (część `check.sh`):
  nazwy muszą istnieć w źródłach Lineage 18.1, inaczej build pada albo zmiana nic nie robi.
- Glify zetaOS tylko dla aplikacji systemu (`com.android.`, `org.lineageos.`, `com.zetaos.`).
  Aplikacje użytkownika (TikTok, WhatsApp...) zawsze zostają ze swoją ikoną.
- Nie wstawiaj IMEI ani numerów seryjnych nigdzie. Nie kopiuj cudzych marek 1:1.
- Nie twierdź, że coś działa na telefonie, jeśli test na telefonie tego nie pokazał.

## Narzędzia w repo

- `tools/setup.sh` (raz), `tools/build_apk.sh all`: APK bez drzewa Androida.
- `tests/jvm/setup.sh` (raz), `tests/check.sh`: wszystko bez telefonu (kontrole repo,
  overlaye, autotest skryptów na udawanym Androidzie, testy JVM i rendery Robolectric do
  `tests/out/render/`).
- Na telefonie (użytkownik, w Ubuntu):
  `cd ~/zetaos/vendor/zetaos && git pull && ./tools/install.sh && ./tests/run_all.sh`
- Pełny build (użytkownik): kopia `cp /mnt/d/zetaos.zip /mnt/d/zetaos_backup.zip`, potem
  `cd ~/zetaos && source build/envsetup.sh && lunch lineage_jackpotlte-userdebug && mka bacon`,
  zip z `out/target/product/jackpotlte/` na `D:\zetaos.zip`, w PowerShell `adb reboot recovery`
  i `adb sideload D:\zetaos.zip` (na „Signature verification failed” Yes; 47% to normalny koniec).

## Zrobione (wersja 136)

- Etap 1: nowe ikony wektorowe, wyglądy Złote / Kolorowe / Szkło (menu ekranu głównego), te same
  glify w kaflach panelu. Sprawdzone na telefonie testami (przełączanie stylów); wygląd ocenia user.
- Etap 2: ZetaWalls (Tapety). Menu „Tapeta” i Ustawienia zetaOS (Wyświetlacz) ją otwierają.
- Ikony wolno upuścić w dowolne puste miejsce siatki (puste komórki `empty:` w `HomeLayout`).
- Etap 3 (kod gotowy, NIE sprawdzony na telefonie): panel zetaOS zamiast panelu Androida.
  14 kafli (4 w rzędzie), karta muzyki, powiadomienia z przesunięciem, akcjami, odpowiedzią,
  grupami, odłożeniem i „Wyczyść wszystko”, pociągnięcie z całej górnej krawędzi (pasek 22 dp),
  blokada panelu Androida `StatusBarManager.disable(DISABLE_EXPAND)` z bezpiecznikiem (flaga jest
  przypięta do procesu ZetaDrop, `onDestroy` i brak nasłuchu powiadomień ją zdejmują; przełącznik
  „Panel zetaOS zamiast panelu Androida” w Ustawieniach Kropli). Nie zrobione: zmiana kolejności
  kafli, kafel Nagrywanie tylko otwiera Recorder, Hotspot tylko otwiera stronę Androida.
- Etap 4 (łatka gotowa, NIE zbudowana ani niesprawdzona na telefonie): `patches/Trebuchet/` skraca
  limit przytrzymania w ostatnich aplikacjach 300 do 140 ms i daje wibrację w chwili rozpoznania.
  `tools/apply_patches.sh` nakleja ją (też automatycznie z `vendorsetup.sh`). Sprawdzona tylko tym, że
  nakłada się na czysty plik z LineageOS 18.1. Wymaga pełnego builda (`mka bacon`) i flasha.

- Wygląd aplikacji systemowych (overlay, wymaga pełnego builda, NIE sprawdzone): kolory (czarny pasek,
  złoty akcent) w Wiadomościach, Kontaktach, Zegarze, Elevenie, Recorderze i Jelly; ikony strony
  głównej Ustawień Androida w stylu zetaOS (15 glifów w kolorze akcentu). Nazwy sprawdza
  `tests/static/overlays.py`. NIE zrobione: ikony paska stanu (poziomy sygnału i baterii to listy
  wariantów, osobna robota), ikony startowe tych aplikacji, Telefon (Dialer), Kalendarz (Etar),
  Galeria (brak definicji kolorów w jednym pliku), Aparat, Kalkulator. Układu ekranów overlay nie zmieni.

- ZetaApps (`packages/ZetaApps`, wersja 140): własne aplikacje zetaOS w jednym APK, każda z ikoną w szufladzie:
  Zegar (alarmy z usługą dzwonienia, minutnik, stoper), Galeria, Dyktafon, Kalendarz (miesiąc, wydarzenia z
  CalendarContract, nowe przez edytor systemu), Pliki (wymaga zgody na wszystkie pliki, install.sh ją daje),
  Muzyka (MediaStore, usługa w tle z powiadomieniem), Przeglądarka (WebView), Kontakty, Telefon (klawiatura
  dzwoni przez ACTION_CALL, ostatnie, ulubione; rozmowami zajmuje się Android, nie jesteśmy domyślnym
  dialerem), Wiadomości (czyta SMS-y i wysyła; nie jest domyślną aplikacją SMS, więc nowe wiadomości
  odbiera i zapisuje Android), Aparat (Camera2: podgląd, zdjęcie do DCIM/Camera, przód/tył, bez wideo).
  Styl z klocków ZetaPage (to samo szkło co Ustawienia), NIE jeszcze 1:1 z makiety
  `docs/mockups/aplikacje-szklo.html`. NIEsprawdzone na telefonie. install.sh daje uprawnienia.
  Aplikacje systemowe Lineage zostają w telefonie obok.

## Następne

- Wyniki z telefonu: Etap 3 (panel, powiadomienia, blokada panelu Androida) i Etap 4 po flashu.
- Własne aplikacje (Galeria, Kalendarz).

## Co dalej

Patrz `docs/NOTATKI.md`. Proponowana kolejność: aplikacja Tapety (APK) → nowe ikony
z `docs/mockups/ikony.html` (wyglądy Złoty, Kolorowy, Szkło) → panel zetaOS zamiast panelu
Androida → przytrzymanie paska (łatka Trebuchet) → własne aplikacje (Galeria, Kalendarz).
