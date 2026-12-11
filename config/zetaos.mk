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
