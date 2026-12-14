# zetaOS product config
# Inherit this FIRST in device/samsung/jackpotlte/lineage_jackpotlte.mk
# so these overlays win over vendor/lineage ones.

ZETAOS_VERSION := 1.0

PRODUCT_PACKAGE_OVERLAYS += vendor/zetaos/overlay
PRODUCT_ENFORCE_RRO_EXCLUDED_OVERLAYS += vendor/zetaos/overlay

PRODUCT_PRODUCT_PROPERTIES += \
    ro.zetaos.version=$(ZETAOS_VERSION)

# Boot animation: /product/media is checked before /system/media,
# so this wins over Lineage's bootanimation.zip without a conflict.
PRODUCT_COPY_FILES += \
    vendor/zetaos/bootanimation/bootanimation.zip:$(TARGET_COPY_OUT_PRODUCT)/media/bootanimation.zip

# Fonts: Space Grotesk (headlines) + Inter (body), OFL licensed
PRODUCT_COPY_FILES += \
    vendor/zetaos/fonts/fonts_customization.xml:$(TARGET_COPY_OUT_PRODUCT)/etc/fonts_customization.xml \
    vendor/zetaos/fonts/SpaceGrotesk-Regular.ttf:$(TARGET_COPY_OUT_PRODUCT)/fonts/SpaceGrotesk-Regular.ttf \
    vendor/zetaos/fonts/SpaceGrotesk-Medium.ttf:$(TARGET_COPY_OUT_PRODUCT)/fonts/SpaceGrotesk-Medium.ttf \
    vendor/zetaos/fonts/SpaceGrotesk-Bold.ttf:$(TARGET_COPY_OUT_PRODUCT)/fonts/SpaceGrotesk-Bold.ttf \
    vendor/zetaos/fonts/Inter-Regular.otf:$(TARGET_COPY_OUT_PRODUCT)/fonts/Inter-Regular.otf \
    vendor/zetaos/fonts/Inter-Medium.otf:$(TARGET_COPY_OUT_PRODUCT)/fonts/Inter-Medium.otf \
    vendor/zetaos/fonts/Inter-Bold.otf:$(TARGET_COPY_OUT_PRODUCT)/fonts/Inter-Bold.otf

# Kropla (the drop): activity pill at the top of the screen
PRODUCT_PACKAGES += \
    ZetaDrop \
    ZetaGoldAccent \
    ZetaHome \
    ZetaWalls \
    ZetaApps

# Calendar access for the home screen, granted on first boot
PRODUCT_COPY_FILES += \
    vendor/zetaos/permissions/default-permissions-zetaos.xml:$(TARGET_COPY_OUT_PRODUCT)/etc/default-permissions/default-permissions-zetaos.xml

# Kropla keeps running: on the power-save whitelist it may start its service after boot.
PRODUCT_COPY_FILES += \
    vendor/zetaos/permissions/zetaos-sysconfig.xml:$(TARGET_COPY_OUT_PRODUCT)/etc/sysconfig/zetaos-sysconfig.xml

# Liquid glass: SurfaceFlinger blurs behind the shade, quick settings and zetaOS panels.
# Too slow on a given device? adb shell setprop persist.sys.sf.disable_blurs 1, then reboot.
PRODUCT_PRODUCT_PROPERTIES += \
    ro.surface_flinger.supports_background_blur=1 \
    ro.sf.blurs_are_expensive=1
