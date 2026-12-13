package android.media;

/**
 * Not a real class: only its nested types are used. Robolectric's shadows mention types
 * that Android 11 does not have yet; tests/jvm/run.sh compiles this file and keeps just
 * the nested classes, so the real AudioManager is untouched.
 */
public class AudioManager {
    public interface OnCommunicationDeviceChangedListener {
    }
}
