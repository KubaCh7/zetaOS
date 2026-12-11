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
