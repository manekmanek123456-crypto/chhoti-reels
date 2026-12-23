package com.gagan.chhotireels;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends Activity {

    private static final int PICK_FOLDER = 1;

    private final List<Uri> videos = new ArrayList<>();
    private ViewPager2 pager;
    private ExoPlayer player;
    private PlayerView current;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        player = new ExoPlayer.Builder(this).build();
        player.setRepeatMode(Player.REPEAT_MODE_ONE);

        FrameLayout root = new FrameLayout(this);
        pager = new ViewPager2(this);
        pager.setOrientation(ViewPager2.ORIENTATION_VERTICAL);
        root.addView(pager);

        // Upar-left kone ko der tak dabane se folder badlega (sirf bade ke liye)
        View secret = new View(this);
        secret.setOnLongClickListener(v -> { pickFolder(); return true; });
        root.addView(secret, new FrameLayout.LayoutParams(150, 150));
        setContentView(root);

        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                pager.post(() -> play(position));
            }
        });

        String saved = getPreferences(MODE_PRIVATE).getString("folder", null);
        if (saved == null) pickFolder();
        else load(Uri.parse(saved));
    }

    private void pickFolder() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK_FOLDER);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_FOLDER || result != RESULT_OK || data == null) return;
        Uri folder = data.getData();
        getContentResolver().takePersistableUriPermission(folder,
                Intent.FLAG_GRANT_READ_URI_PERMISSION);
        getPreferences(MODE_PRIVATE).edit().putString("folder", folder.toString()).apply();
        load(folder);
    }

    private void load(Uri folder) {
        List<String[]> found = new ArrayList<>();
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(
                folder, DocumentsContract.getTreeDocumentId(folder));
        String[] columns = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE};
        try (Cursor c = getContentResolver().query(children, columns, null, null, null)) {
            while (c != null && c.moveToNext()) {
                String type = c.getString(2);
                if (type != null && type.startsWith("video/")) {
                    found.add(new String[]{c.getString(0), c.getString(1)});
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Folder nahi khula, dobara chuno", Toast.LENGTH_LONG).show();
        }

        // Naam ke order mein: 01, 02, 03 ...
        Collections.sort(found, (a, b) -> a[1].compareToIgnoreCase(b[1]));

        player.stop();
        videos.clear();
        for (String[] f : found) {
            videos.add(DocumentsContract.buildDocumentUriUsingTree(folder, f[0]));
        }

        if (videos.isEmpty()) {
            pager.setAdapter(null);
            Toast.makeText(this, "Is folder mein video nahi mili", Toast.LENGTH_LONG).show();
            return;
        }

        pager.setAdapter(new Pages());
        // Beech se shuru karte hain taaki dono taraf endless swipe ho
        int middle = Integer.MAX_VALUE / 2;
        int start = middle - (middle % videos.size());
        pager.setCurrentItem(start, false);
        pager.post(() -> play(start));
    }

    private void play(int position) {
        if (videos.isEmpty() || position != pager.getCurrentItem()) return;
        RecyclerView list = (RecyclerView) pager.getChildAt(0);
        Page page = (Page) list.findViewHolderForAdapterPosition(position);
        if (page == null) {
            pager.post(() -> play(position));
            return;
        }
        if (current != null) current.setPlayer(null);
        current = page.view;
        current.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri(videos.get(position % videos.size())));
        player.prepare();
        player.play();
    }

    private class Pages extends RecyclerView.Adapter<Page> {
        @NonNull
        @Override
        public Page onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            PlayerView view = new PlayerView(MainActivity.this);
            view.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            view.setUseController(false);
            // Tap = pause / play
            view.setOnClickListener(v -> {
                if (player.isPlaying()) player.pause();
                else player.play();
            });
            return new Page(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Page page, int position) {
        }

        @Override
        public int getItemCount() {
            return Integer.MAX_VALUE;
        }
    }

    private static class Page extends RecyclerView.ViewHolder {
        final PlayerView view;

        Page(PlayerView v) {
            super(v);
            view = v;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        player.play();
    }

    @Override
    protected void onStop() {
        super.onStop();
        player.pause();
    }

    @Override
    protected void onDestroy() {
        player.release();
        super.onDestroy();
    }
}
