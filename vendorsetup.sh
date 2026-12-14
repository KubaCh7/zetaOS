# Sourced automatically by build/envsetup.sh
# Adds "zetaOS" to the version string: 18.1-YYYYMMDD-UNOFFICIAL-zetaOS-jackpotlte
export TARGET_UNOFFICIAL_BUILD_ID=zetaOS

# Patches for upstream apps (patches/<App>/*.patch), e.g. Trebuchet. Safe to repeat; a miss only warns.
[ -x vendor/zetaos/tools/apply_patches.sh ] && ANDROID_BUILD_TOP="$(pwd)" sh vendor/zetaos/tools/apply_patches.sh || echo "zetaOS: patches did not all apply, see above"
