# zetaOS: notatki, co dalej

Lista życzeń z rozmowy (13.12.2026), z oceną, co da się zrobić i jak. Kolejność to propozycja.
Mockup nowych ikon: `docs/mockups/ikony.html` (obraz: `docs/mockups/ikony.png`).

## 1. Centrum sterowania zetaOS zamiast systemowego

Cel: systemowy panel (ściągany z góry) znika, a panel z kropli przejmuje całą jego rolę.

- **Zablokowanie panelu Androida:** ZetaDrop jest podpisany kluczem platformy, więc dostaje
  uprawnienie `STATUS_BAR` i może wywołać `StatusBarManager.disable(DISABLE_EXPAND)`. Wtedy
  pociągnięcie z góry nie otwiera panelu Androida. Samo APK.
- **Pociągnięcie z całej szerokości ekranu:** dziś działa tylko uchwyt na kropli. Trzeba okna
  dotyku przez całą górną krawędź (jak teraz uchwyt), które otwiera panel zetaOS.
- **Bezpiecznik:** jeśli kropla nie działa albo się wysypie, blokada musi zejść sama (inaczej
  telefon zostaje bez powiadomień). Blokada tylko wtedy, gdy usługa żyje; zdjęcie w `onDestroy`
  i przy starcie.
- **Ekran blokady:** na zablokowanym telefonie panel pokazuje tylko to, na co pozwalają
  ustawienia prywatności (ta reguła już jest w `DropService.lockRule`).
- Ryzyko: część rzeczy z panelu Androida żyje tylko w SystemUI (np. powiadomienia
  z odpowiedzią w treści, kontrolki multimediów, mostek sterowania urządzeniami). Każdą trzeba
  odtworzyć w panelu zetaOS albo świadomie pominąć.

## 2. Wszystko, co jest w panelu Androida, ma być w panelu zetaOS

- **Powiadomienia:**
  - przesunięcie w bok usuwa (`NotificationListenerService.cancelNotification(key)`), „Wyczyść wszystko”,
  - grupy z rozwijaniem, akcje (przyciski z powiadomienia), odpowiedź w treści (RemoteInput),
  - przytrzymanie: wycisz, ustawienia kanału, odłóż,
  - wygląd jak reszta systemu: szklana karta z krawędzią 1 dp.
- **Kafle:** Wi-Fi, Bluetooth, latarka, cisza, samolot, lokalizacja, tryb ciemny, obrót,
  hotspot, oszczędzanie baterii, nagrywanie ekranu, dane, NFC; edycja kolejności;
  przytrzymanie otwiera ustawienia danej rzeczy. Kafle aplikacji (TileService) z innych apek:
  do sprawdzenia, czy da się je hostować poza SystemUI (najpewniej nie bez patcha).
- **Suwaki:** jasność (jest), głośność.
- **Muzyka:** karta odtwarzacza z okładką i paskiem postępu.
- Na górze: zegar, data, bateria, skrót do Ustawień.

## 3. Ikony w całym systemie

- Nowy zestaw rysunków (mockup): grubsza linia 1,75, zaokrąglone końce, półprzezroczyste złote
  wypełnienie, kafel z połyskiem i krawędzią. Trzy wyglądy do wyboru: Złoty (przezroczyste złoto),
  Kolorowy (biały glif na kolorowym kaflu) i Szkło. Mockup oceniony jako ładny: zostają wszystkie trzy.
- Gdzie: ekran główny i szuflada (APK), kafle panelu zetaOS (APK), pasek stanu i ikony
  Ustawień Androida (overlay SystemUI i Settings, pełny build, każda nazwa przez
  `tests/static/overlays.py`).
- **Aplikacje zainstalowane przez użytkownika (TikTok, WhatsApp, Chrome...) zawsze zostają ze
  swoją ikoną.** Glif zetaOS dostają tylko aplikacje systemu (Android, LineageOS, zetaOS).
  Obca ikona może najwyżej siedzieć na kaflu zetaOS w wybranym wyglądzie, bez podmiany rysunku.

## 4. Aplikacje systemowe w stylu zetaOS (aparat, galeria i reszta)

Uczciwie: przerobić wygląd cudzych aplikacji można tylko częściowo. Życzenie: naprawdę wszystko
(galeria, aparat, telefon, kalendarz) w stylu zetaOS. Da się to osiągnąć tylko własnymi
aplikacjami zetaOS, po kolei, każda to osobny etap.

- **Kolory, zaokrąglenia, przełączniki, menu, okna dialogowe:** idą z motywu systemu, więc
  overlay frameworka (Etap 5) już je zmienia w apkach na motywie systemowym.
- **Aplikacje z własnym motywem** (Aperture, Galeria, Zegar, Kalkulator...): tylko overlay ich
  własnych kolorów i ikon, osobno dla każdej, i tylko tam, gdzie nazwy są w zasobach.
  Układ ekranów zostaje ich.
- **Pełny wygląd zetaOS:** tylko własne aplikacje zetaOS w miejsce systemowych. Rozsądny
  kandydat na start: Galeria (prosta) i Zegar/minutnik (pasują do kropli). Aparat to dużo pracy
  (sterowniki, tryby) i nie polecam pisać go od zera.

## 5. Aplikacja Tapety

- Nowa aplikacja (APK, `packages/ZetaWalls`): siatka tapet zetaOS (złota i 4 do 6 nowych
  w tym stylu: czarno-złote fale, szkło, gradienty), podgląd na ekranie głównym i blokady,
  „Ustaw na ekranie głównym / blokady / oba”.
- Ustawienie przez `WallpaperManager`; szkło w ZetaHome i ZetaDrop już przeładowuje się na
  `WALLPAPER_CHANGED`, więc zmiana od razu działa wszędzie (karty, szuflada, panel, kafle).
- Wejście z menu ekranu głównego (dziś „Tapeta” otwiera wybór Androida) i z Ustawień zetaOS.
- Tapety: generowane albo rysowane, własne (bez cudzych grafik).

## 6. Przytrzymanie paska na dole (wejście w ostatnie aplikacje)

- Dziś: pociągnięcie w górę i przytrzymanie działa słabo. Ostatnie aplikacje rysuje Trebuchet
  (Quickstep), a ZetaHome jest tylko ekranem głównym, więc to tryb „zastępczy” Androida.
- Krok 1 (już w buildzie Etapu 5): przytrzymanie rozpoznawane wcześniej (progi prędkości).
- Krok 2: łatka w Trebuchet (`patches/Trebuchet`, nakładana skryptem przed buildem): krótszy
  limit zatrzymania palca (dziś na sztywno 300 ms), wyraźny sygnał wibracją w chwili
  rozpoznania (jak w iOS i One UI), szybsze wejście karty aplikacji.
- Krok 3 (jeśli dalej źle): własne „ostatnie aplikacje” w stylu zetaOS. To duża praca.

## Kolejność (propozycja)

1. Wyniki z telefonu po flashu Etapu 5 (przełączniki, menu, powiadomienia, klawiatura).
2. Tapety (samo APK, szybki efekt w całym systemie).
3. Ikony z mockupu w ZetaHome i panelu (APK), potem pasek stanu i Ustawienia (pełny build).
4. Panel zetaOS jako jedyny: najpierw komplet funkcji (powiadomienia, kafle, muzyka), dopiero
   na końcu blokada panelu Androida, z bezpiecznikiem.
5. Aplikacje: overlaye kolorów dla systemowych, potem ewentualnie własna Galeria i Zegar.
