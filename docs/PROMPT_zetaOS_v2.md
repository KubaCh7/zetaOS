# zetaOS v2: prompt dla Claude

Wklej ten cały plik jako pierwszą wiadomość w nowej sesji. Odpowiadaj po polsku, krótko.

---

## Kontekst projektu

- **zetaOS** to własny ROM na Samsung Galaxy A8 2018 (SM-A530F, jackpotlte, Exynos 7885, Mali-G71 MP2, 1080x2220).
- Bazuje na LineageOS 18.1 (Android 11).
- Repo: `KubaCh7/zetaOS`, w drzewie builda jest sklonowane do `~/zetaos/vendor/zetaos`.
- Maszyna do builda: WSL2 Ubuntu 20.04, użytkownik `kuba`, drzewo w `~/zetaos`.
- Wzór wyglądu: plik Figma `HiObVDt3f39HDtlECvDvJE` (strona 0:1, rzędy „System zetaOS · mockupy”) i 30-sekundowe wideo showcase zrobione z tych mockupów.
- Kolory: złoto `#F2D18F` (gradient `#F0D79E` → `#A8844F`), czerń kropli `#050506`, ciemne karty `#1C1C1E`, szary `#8E8E93`.
- Fonty: Inter (body) i Space Grotesk (nagłówki), jako `zeta-body` i `zeta-headline`.

### Co już istnieje

- `packages/ZetaHome`: launcher (ekran główny, strony, szuflada, karta kalendarza). Ma 4 style ikon: Kropla, Apple, Szkło, Ciemne. Ma też szkło z rozmytej tapety (`Glass.java`) i animację powrotu do ikony (`landInto`).
- `packages/ZetaDrop`: kropla (dynamic island), szybkie ustawienia z kropli (`QsPanel`) i zetaOS Ustawienia. Strony: główna, Kropla, Dźwięk, Szukaj, Wi-Fi, Bluetooth, Wyświetlacz, Bateria, Zabezpieczenia, Powiadomienia, Aplikacje, O telefonie. Baza stron to `ZetaPage`.
- `overlay/frameworks/base/packages/SystemUI`: ekran blokady (duży zegar pod datą) i ciemne karty powiadomień.
- `config/zetaos.mk`: overlaye, fonty, bootanimacja, `ro.surface_flinger.supports_background_blur=1`.
- `prebuilt/*.apk`: gotowe APK do instalacji przez adb bez flasha. Budowane lokalnie przez aapt2, javac, d8 i apksigner z kluczem platform.

### Komendy

Pełny build w Ubuntu:
```bash
cd ~/zetaos/vendor/zetaos && git pull && cd ~/zetaos && source build/envsetup.sh && lunch lineage_jackpotlte-userdebug && mka bacon
```

Kopiowanie zipa. Podaj dokładną nazwę pliku, bo `*` łapie kilka zipów:
```bash
cp -v ~/zetaos/out/target/product/jackpotlte/lineage-18.1-RRRRMMDD-UNOFFICIAL-zetaOS-jackpotlte.zip /mnt/d/zetaos.zip
```

Flash w PowerShell:
1. `adb reboot recovery`
2. Na telefonie: Apply update → Apply from ADB.
3. `adb devices` musi pokazać `sideload`.
4. `adb sideload D:\zetaos.zip`.
5. Przy „Signature verification failed” wybierz Yes. Komunikat „47% connection reset” to normalne zakończenie.

Same aplikacje, bez flasha:
- W Ubuntu: `cd ~/zetaos/vendor/zetaos && git pull && cp prebuilt/*.apk /mnt/d/`
- W PowerShell: `adb install -r D:\ZetaDrop.apk` i `adb install -r D:\ZetaHome.apk`

Komendy adb idą do PowerShell, a komendy `cp`, `git` i build do Ubuntu.

### Zasady

- Nigdy nie dawaj IMEI ani numerów seryjnych do repo, do UI ani nigdzie publicznie.
- Żadnych fałszywych ekranów blokady, które obchodzą zabezpieczenia.
- Nie odtwarzaj 1:1 cudzych marek. „Apple” jako nazwa stylu ikon zostaje, ale bez logo i assetów Apple.
- Każda zmiana w SystemUI albo frameworku oznacza pełny build i flash. Przed flashem kopia: `cp /mnt/d/zetaos.zip /mnt/d/zetaos_backup.zip`.
- Mów wprost, czego się nie da albo co jest iluzją. Nie udawaj, że coś działa, jeśli tego nie sprawdziłeś.

---

## 1. Błędy widoczne na zdjęciach z telefonu (napraw najpierw)

1. **Szuflada prześwituje.** Przez arkusz szuflady widać pod spodem ekran główny: napis „December 13”, „No events” i ikony z pierwszej strony. Wygląda jak bug, nie jak szkło.
   - Przy otwarciu szuflady chowaj ekran główny: `home` alpha → 0, scale 0.94, blur.
   - Arkusz ma być rozmytą tapetą z ciemnym filmem, a nie przezroczystą warstwą nad ikonami.
   - Po zamknięciu szuflady ekran główny wraca animacją.
2. **Krawędź szkła jest za gruba i za biała.**
   - Na arkuszu szuflady wygląda jak biała ramka telefonu.
   - Rim ma mieć 1 px w dp, jasny tylko u góry i po lewej (ok. 45% alpha), a w dół zanikać do 6%.
   - Zaokrąglenie arkusza ma pasować do ekranu.
3. **Ikony „Szkło” mają ukośne paski.** Albo to banding gradientu, albo moiré z aparatu. Sprawdź screenshotem przez `adb exec-out screencap -p`. Jeśli to banding:
   - włącz dithering (`paint.setDither(true)`),
   - dodaj delikatny szum albo większą alfę gradientu.
4. **Ikona aparatu w stylu Szkło jest przycięta z lewej.** Na zdjęciu „amera”, kafel ucięty. Sprawdź bounds i padding w `DropIcon.onBoundsChange`, `clipPath` i to, czy GridLayout nie przycina pierwszej kolumny.
5. **Język:** system jest po angielsku („Search apps”, „ALL APPS”, „December”).
   - Zostaw tłumaczenia przez `L.t`, ale sprawdź, czy po przełączeniu na polski wszystko się zmienia.
   - Dodaj w Ustawieniach → Język szybki przełącznik PL/EN.
6. **Zamykanie apki nie trafia ładnie do ikony.** Obecne `landInto` odpala się w `onResume`, już po systemowej animacji Quickstep, więc widać dwie animacje po sobie. Zobacz punkt 3.
7. **Przytrzymanie home (gest do „ostatnich apek”) działa wolno.** To zastępczy RecentsActivity z Quickstep, który Android używa dla launchera innego niż Trebuchet. Zobacz punkt 3.

## 2. Liquid glass wszędzie

- **Suwaki (`Slider`) w stylu liquid glass:**
  - szklany tor z rozmytą tapetą,
  - wypełnienie złote, półprzezroczyste, z połyskiem,
  - przy przeciąganiu pigułka puchnie o 4 dp i lekko się rozciąga w kierunku ruchu (stretch jak ciecz), po puszczeniu sprężynuje,
  - ikona po lewej zmienia się z poziomem: głośność 0/1/2 fale, jasność słońce małe/duże.
- **Przełączniki (`Toggle`) w szkle:** kciuk jak szklana kropla, która przy przesuwaniu się rozciąga.
- **Segmenty (`segRow`):** zaznaczenie jako szklana pigułka, która przesuwa się animacją między opcjami, a nie przeskakuje.
- **Szybkie ustawienia:**
  - kafle jako szkło, włączone mają złoty połysk,
  - prawdziwy blur systemu przez `setBackgroundBlurRadius`; sprawdź, czy działa po buildzie z `supports_background_blur=1`,
  - jeśli nie działa, fallback to rozmyta tapeta.
- **Panel powiadomień i ekran blokady w SystemUI:** szklane karty z rimem przez overlay i kolory. Blur shade'a włącza się sam przy `supports_background_blur=1`, więc sprawdź płynność na Mali-G71.
- **Dock na dole ekranu głównego:** szklana belka na 4 ulubione aplikacje, jak w iOS. Opcjonalny, włączany w menu przytrzymania.
- **Foldery** na ekranie głównym: przeciągnij ikonę na ikonę. Folder to szklany kafel 3x3 mini ikon, otwiera się jako duża szklana karta.
- **Menu przytrzymania** na ekranie głównym i na ikonie: zamiast PopupMenu z Androida szklana karta w stylu iOS. Dla ikony: „Usuń z ekranu”, „Informacje o aplikacji”, „Odinstaluj”, skróty aplikacji (`LauncherApps.getShortcuts`).
- **Wydajność:**
  - blur liczony raz na zmianę tapety,
  - żadnej alokacji w `onDraw`,
  - sprawdź 60 fps przez `adb shell dumpsys gfxinfo com.zetaos.home` (janky frames < 5%).

## 3. Launcher zintegrowany z Quickstep (prawdziwa naprawa recents i zamykania)

**Problem:** na Androidzie 11 tylko launcher z Quickstep, czyli Trebuchet/Launcher3, dostaje szybkie „ostatnie aplikacje” i animację zamknięcia apki do ikony (RemoteAnimation przez `QuickstepAppTransitionManagerImpl` i `RecentsAnimation`). Każdy inny launcher dostaje wolny fallback i miganie Lineage.

**Plan:**
1. Zrób z ZetaHome warstwę wyglądu wewnątrz Trebuchet (`packages/apps/Trebuchet`). Niech Trebuchet będzie domyślnym HOME z wyglądem zetaOS:
   - własny `Workspace`/`CellLayout` look (karta kalendarza jako widget albo QSB-zamiennik),
   - siatka 4x6, styl ikon przez `IconProvider`/`IconFactory`,
   - szuflada jako arkusz,
   - overlay zasobów: kolory, dimens, `device_profiles.xml`.
2. Zmiany w Trebuchet trzymaj jako patche w `vendor/zetaos/patches/Trebuchet/*.patch`. Dodaj skrypt `vendor/zetaos/apply_patches.sh`, który je nakłada (`git am`), żeby `repo sync` ich nie kasował.
3. Wyłącz ZetaHome jako HOME albo przerób go na bibliotekę widoków, której używa Trebuchet.
4. Zamykanie do ikony: Launcher3 robi to sam (`FloatingIconView`). Upewnij się, że ikony mają kształt squircle (`IconShape` overlay: `config_icon_mask`).
5. Recents: kafle w stylu zetaOS (szkło, zaokrąglenie 30 dp, nazwa apki nad kartą), szybkie wejście, przyciski „Wyczyść wszystko” w szkle.
6. Gest home: przytrzymanie ma wejść w recents w mniej niż 250 ms.

Zanim zaczniesz, powiedz wprost, ile to roboty i co może się zepsuć. Zachowaj ZetaHome jako fallback, dopóki Trebuchet z wyglądem zetaOS nie przejdzie testów.

## 4. Styl zetaOS we wszystkich aplikacjach

- **RRO overlay dla `android` (framework):**
  - `colorAccent` złoto, ciemne tła `#000`/`#1C1C1E`,
  - zaokrąglenia dialogów 28 dp, przyciski jako pigułki,
  - przełączniki i suwaki w stylu zetaOS (`Theme.DeviceDefault` overlay: `config_buttonCornerRadius`, `config_dialogCornerRadius`, kolory `system_*` jeśli są w 11),
  - czcionki Inter / Space Grotesk.
  - Overlay ma działać w apkach systemowych: Telefon, Wiadomości, Zegar, Kalkulator, Pliki, Galeria, Aperture, Etar, Jelly.
- **Ustawienia Androida (`com.android.settings`):** overlay kolorów, ikon i zaokrągleń, żeby podstrony, do których odsyłamy (hasło Wi-Fi, PIN, uprawnienia), nie wyglądały jak z innego systemu. Kolory kafli Homepage jak w zetaOS, ikony złote na czarnym.
- **Ikony aplikacji systemowych:** dla stylów Kropla/Szkło/Ciemne dorób brakujące glify (pobieranie, rejestrator, radio FM, kontakty, poczta, przeglądarka, sklep, Google) i spójne glify dla aplikacji z zewnątrz.
- **Klawiatura AOSP/LatinIME:** ciemny motyw ze złotym akcentem przez overlay.
- **Bootanimacja:** kropla, która spada i rozlewa się w logo zetaOS (już jest; sprawdź, że pasuje do stylu szkła).

## 5. Nowe funkcje, które powinny być

- **Ekran blokady:**
  - ciemne szklane kółka na latarkę i aparat na dole (wymaga nowych zasobów w overlay SystemUI; sprawdź `--auto-add-overlay`),
  - styl zegara do wyboru w Ustawieniach → Ekran blokady.
- **Centrum sterowania (QsPanel):** kafel nagrywania ekranu, hotspot, tryb ciemny, rotacja, oszczędzanie baterii; edycja kolejności kafli przez przytrzymanie.
- **Kropla:**
  - timer i stoper,
  - nawigacja z Map, jeśli jest powiadomienie z progress,
  - nagrywanie ekranu,
  - hotspot,
  - AirDrop-like „udostępnianie w pobliżu” tylko jako wskaźnik, bez udawania funkcji.
- **Ustawienia:**
  - strona Ekran główny (styl ikon, siatka, dock, tapeta, rozmiar ikon),
  - strona Ekran blokady,
  - strona Gesty,
  - strona Kopia zapasowa ustawień zetaOS (eksport/import JSON prefs),
  - Aktualizacje (sprawdza wersję `ro.zetaos.version` z pliku na GitHub releases).
- **Widżety ekranu głównego** w stylu kropli: pogoda (bez klucza API: open-meteo), bateria, muzyka.
- **Tapety zetaOS:** 4-6 tapet w złoto-czarnym stylu w `/product/media/wallpapers` i wybór w Ustawienia → Wyświetlacz → Tapeta.

## 6. Testy: testerzy systemu (obowiązkowe)

Zrób w repo folder `tests/` z działającymi testami. Każdy test ma dać wynik PASS/FAIL i działać z PowerShell albo z Ubuntu przez adb.

1. **`tests/smoke.ps1` i `tests/smoke.sh`** (smoke test po flashu albo po instalacji APK):
   - `adb wait-for-device`, sprawdza `sys.boot_completed`,
   - wersję `ro.zetaos.version`,
   - `ro.surface_flinger.supports_background_blur`,
   - czy `com.zetaos.home` jest domyślnym HOME (`cmd role get-role-holders android.app.role.HOME`),
   - czy `com.zetaos.drop` działa (`pidof`) i ma włączone NotificationListener i Accessibility,
   - że w `logcat -b crash` nie ma crashy `com.zetaos.*` ani `com.android.systemui`.
2. **Test każdej strony Ustawień:** `am start` na każdą aktywność (`SystemSettingsActivity`, `DisplayActivity`, `BatteryActivity`, `SecurityActivity`, `NotificationsActivity`, `AppsActivity`, `AboutActivity`, `WifiActivity`, `BluetoothActivity`, `SoundActivity`, `SettingsActivity`, `SettingsSearchActivity`). Dla każdej:
   - odczekaj 2 s, zrób screenshot do `tests/out/`,
   - sprawdź, że aktywność jest na wierzchu (`dumpsys activity activities | findstr mResumedActivity`),
   - sprawdź, że nie było crasha.
3. **Test ekranu głównego:**
   - start HOME,
   - otwarcie szuflady (swipe up przez `input swipe`), screenshot,
   - sprawdzenie, że pod szufladą NIE widać ekranu głównego (porównanie jasności regionu karty kalendarza przed i po),
   - wpisanie „set” w szukajce (`input text`), Enter, sprawdzenie, że otworzyły się Ustawienia,
   - powrót do domu,
   - każdy z 4 stylów ikon: przełącz przez `am broadcast` albo prefs i zrób screenshot.
4. **Test kropli:**
   - `input keyevent VOLUME_UP` i screenshot (kropla głośności widoczna),
   - podłączenie ładowarki symulowane przez `dumpsys battery set ac 1`, potem `dumpsys battery reset`,
   - powiadomienie testowe (`cmd notification post -S bigtext -t "Test" tag "zetaOS test"`) i sprawdzenie, że kropla je pokazała,
   - QsPanel: swipe w dół z kropli, screenshot, kafel Latarka włącz/wyłącz.
5. **Test wydajności:** `dumpsys gfxinfo com.zetaos.home reset`, potem 10 swipe'ów między stronami i 5 razy szuflada otwórz/zamknij, potem `dumpsys gfxinfo`. FAIL, jeśli janky frames > 10%. To samo dla `com.zetaos.drop` przy QsPanel.
6. **Monkey test:** `adb shell monkey -p com.zetaos.home -p com.zetaos.drop --throttle 100 -v 5000`. FAIL przy każdym crashu albo ANR.
7. **Testy jednostkowe JVM** (bez telefonu) w `packages/*/tests` na czystej Javie: normalizacja wyszukiwania (`SettingsSearchActivity.norm`), ranking szuflady, `Prefs.palette`, mapowanie `DropIcon.glyphFor` dla znanych pakietów.
8. **Raport:** `tests/run_all.ps1` uruchamia wszystko i składa `tests/out/report.html` ze screenshotami i wynikami, który da się otworzyć na PC.
9. **Bez telefonu:** podgląd w przeglądarce, który renderuje glify, style ikon i mockupy stron (jak `ikony.png`), do szybkiego sprawdzenia przed buildem.

Każda zmiana kończy się uruchomieniem testów, które da się puścić bez telefonu. Na końcu daj użytkownikowi jedną komendę do odpalenia testów na telefonie.

## 7. Kolejność pracy

1. Punkt 1 (bugi ze zdjęć) plus `tests/smoke` i testy stron Ustawień. Commit i push.
2. Punkt 2 (szkło: suwaki, przełączniki, QS, karta, szuflada). Commit i push.
3. Punkt 6 w całości (pełny zestaw testerów i raport). Commit i push.
4. Punkt 4 (styl we wszystkich aplikacjach, overlay frameworka i Settings). Pełny build, flash, testy.
5. Punkt 3 (Trebuchet + Quickstep). Najpierw plan i potwierdzenie od użytkownika, potem robota w patchach.
6. Punkt 5 (nowe funkcje), po kolei, każda z testem.

Po każdym kroku podaj krótko:
- co zrobiłeś,
- czy to APK (adb install), czy pełny build,
- dokładne komendy,
- czego nie sprawdziłeś na telefonie.
