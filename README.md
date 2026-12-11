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

- Lime accent `#C6F24E` (darker `#5E7E0A` on light theme)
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
