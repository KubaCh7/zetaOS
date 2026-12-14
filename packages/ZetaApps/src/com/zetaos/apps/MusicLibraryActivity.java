package com.zetaos.apps;

import android.Manifest;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.LinearLayout;

/** Biblioteka: the songs on the phone. A tap plays the song and goes back to the player. */
public class MusicLibraryActivity extends AppPage {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ux.title(this, L.t("Biblioteka", "Library"), null);
        if (!need(L.t("Zezwól na dostęp do muzyki", "Allow access to music"), Manifest.permission.READ_EXTERNAL_STORAGE)) return;
        if (MusicService.queue.isEmpty()) load();
        LinearLayout g = Ux.card(this);
        if (MusicService.queue.isEmpty()) Ux.row(this, g, null, R.drawable.g_music, L.t("Brak muzyki w telefonie", "No music on the phone"), null, null, false);
        for (int i = 0; i < MusicService.queue.size() && i < 500; i++) {
            final int idx = i;
            MusicService.Track t = MusicService.queue.get(i);
            Ux.row(this, g, null, R.drawable.g_music, t.title, t.artist, null, false).setOnClickListener(v -> {
                startForegroundService(new Intent(this, MusicService.class).setAction(MusicService.PLAY).putExtra("index", idx));
                finish();
            });
        }
    }

    private void load() {
        try (Cursor c = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, new String[] {MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST}, MediaStore.Audio.Media.IS_MUSIC + "!=0", null,
                MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")) {
            while (c != null && c.moveToNext()) {
                MusicService.Track t = new MusicService.Track();
                t.id = c.getLong(0);
                t.title = c.getString(1);
                t.artist = c.getString(2) == null || "<unknown>".equals(c.getString(2)) ? "" : c.getString(2);
                MusicService.queue.add(t);
            }
        } catch (RuntimeException e) {
            fail("music", e);
        }
    }
}
