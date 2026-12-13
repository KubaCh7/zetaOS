package android.app.wallpaper;

/**
 * Empty stand-in. Robolectric's wallpaper shadow mentions this newer class in its method
 * signatures; Android 11 does not have it, and without it WallpaperManager fails to load
 * in tests.
 */
public class WallpaperDescription {
}
