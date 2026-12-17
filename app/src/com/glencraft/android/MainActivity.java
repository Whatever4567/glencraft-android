package com.glencraft.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

/** Glencraft native entry - OpenGL world + Canvas HUD + Update Pack loader. */
public final class MainActivity extends Activity
        implements DialogInterface.OnClickListener, HudOverlay.UpdateClickListener {

    private static final int REQ_UPDATE_PACK = 4401;
    private static final int DLG_UPDATE = 1;

    private GameState state;
    private GlencraftView glView;
    private HudOverlay hud;
    private int dialogMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        } catch (Throwable ignored) {}

        state = new GameState();
        try {
            state.audio = new AudioEngine();
        } catch (Throwable t) {
            state.audio = null;
        }

        try {
            UpdatePack.PackConfig cfg = UpdatePack.loadConfig(this);
            state.world = new World(20261217);
            state.player = new Player(state.world);
            state.atlas = new TextureAtlas();
            state.applyPack(cfg);
        } catch (Throwable t) {
            Toast.makeText(this, "World init issue - retrying defaults", Toast.LENGTH_SHORT).show();
            try {
                state.world = new World(20261217);
                state.player = new Player(state.world);
                state.atlas = new TextureAtlas();
            } catch (Throwable t2) {
                finish();
                return;
            }
        }

        FrameLayout root = new FrameLayout(this);
        glView = new GlencraftView(this, state);
        hud = new HudOverlay(this, state);
        hud.setUpdateClickListener(this);
        root.addView(glView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(hud, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        glView.requestFocus();
    }

    @Override
    public void onUpdateClicked() {
        showUpdateDialog();
    }

    private void showUpdateDialog() {
        try {
            dialogMode = DLG_UPDATE;
            CharSequence[] items = new CharSequence[2];
            items[0] = "Install Update Pack (.zip)";
            items[1] = "Reset to Built-In Default";
            AlertDialog.Builder b = new AlertDialog.Builder(this);
            b.setTitle("Glencraft Updates");
            b.setItems(items, this);
            b.setNegativeButton("Cancel", null);
            b.show();
        } catch (Throwable t) {
            Toast.makeText(this, "Could not open update menu", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onClick(DialogInterface dialog, int which) {
        if (dialogMode == DLG_UPDATE) {
            if (which == 0) openUpdatePicker();
            else if (which == 1) resetToDefault();
        }
    }

    private void openUpdatePicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/zip");
            String[] mimes = new String[3];
            mimes[0] = "application/zip";
            mimes[1] = "application/octet-stream";
            mimes[2] = "*/*";
            intent.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
            startActivityForResult(intent, REQ_UPDATE_PACK);
        } catch (Throwable t) {
            try {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                startActivityForResult(Intent.createChooser(intent, "Pick Update Pack"), REQ_UPDATE_PACK);
            } catch (Throwable t2) {
                Toast.makeText(this, "File picker unavailable", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void resetToDefault() {
        try {
            UpdatePack.resetToDefault(this);
            Toast.makeText(this, "Reset to built-in default. Restarting...", Toast.LENGTH_SHORT).show();
            restartGame();
        } catch (Throwable t) {
            Toast.makeText(this, "Reset failed", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_UPDATE_PACK || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try {
            UpdatePack.installFromUri(this, uri);
            Toast.makeText(this, "Update installed! Restarting Glencraft...", Toast.LENGTH_SHORT).show();
            restartGame();
        } catch (Throwable t) {
            Toast.makeText(this, "Update failed - kept previous version", Toast.LENGTH_LONG).show();
        }
    }

    private void restartGame() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            finish();
            startActivity(i);
        } catch (Throwable t) {
            try { recreate(); } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (glView != null) glView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (glView != null) glView.onResume();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (state != null && state.audio != null) state.audio.release();
        } catch (Throwable ignored) {}
    }
}
