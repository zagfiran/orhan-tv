package com.orhanonder.iptvo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Film ve dizi oynatıcısı: MKV, MP4, AVI, TS ve HLS. */
@OptIn(markerClass = UnstableApi.class)
public class PlayerActivity extends Activity {
    private ExoPlayer player;
    private PlayerView view;
    private TextView title;
    private final List<MediaItem> items = new ArrayList<>();
    private int index;
    private long position;
    private boolean soundWarned;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            JSONArray a = new JSONArray(getIntent().getStringExtra("list"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                items.add(new MediaItem.Builder().setUri(o.getString("url"))
                    .setMediaMetadata(new MediaMetadata.Builder().setTitle(o.optString("title")).build()).build());
            }
        } catch (JSONException | NullPointerException e) { finish(); return; }
        if (items.isEmpty()) { finish(); return; }
        if (state != null) { index = state.getInt("i"); position = state.getLong("p"); }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        view = new PlayerView(this);
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        view.setShowSubtitleButton(true);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        title = new TextView(this);
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setShadowLayer(6, 0, 1, Color.BLACK);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        title.setPadding(pad, pad, pad, pad);
        root.addView(title, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        view.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) title::setVisibility);
        setContentView(root);
        view.requestFocus();
    }

    @Override protected void onStart() {
        super.onStart();
        if (items.isEmpty()) return;
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(20000).setReadTimeoutMs(20000);
        player = new ExoPlayer.Builder(this, new DefaultRenderersFactory(this).setEnableDecoderFallback(true))
            .setMediaSourceFactory(new DefaultMediaSourceFactory(http)).setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10000).setSeekForwardIncrementMs(10000).build();
        player.addListener(new Player.Listener() {
            @Override public void onMediaItemTransition(MediaItem m, int why) {
                title.setText(m == null ? "" : m.mediaMetadata.title);
                soundWarned = false;
            }
            @Override public void onRenderedFirstFrame() { Log.i("IptvO", "ilk kare"); }
            @Override public void onPlaybackStateChanged(int s) { if (s == Player.STATE_ENDED) finish(); }
            @Override public void onPlayerError(PlaybackException e) {
                boolean net = e.errorCode >= 2000 && e.errorCode < 3000;
                ask(net ? "Video sunucudan alınamadı. Dosya kapalı olabilir ya da hesabın aynı anda başka bir cihazda açık olabilir."
                        : "Bu cihaz videonun biçimini açamıyor.", e.getErrorCodeName(), true);
            }
            @Override public void onTracksChanged(Tracks t) {
                if (!soundWarned && t.containsType(C.TRACK_TYPE_AUDIO) && !t.isTypeSupported(C.TRACK_TYPE_AUDIO)) {
                    soundWarned = true;
                    ask("Bu cihaz videonun ses biçimini açamıyor, film sessiz oynar.", "", false);
                }
            }
        });
        view.setPlayer(player);
        title.setText(items.get(index).mediaMetadata.title);
        player.setMediaItems(items, index, position);
        player.setPlayWhenReady(true);
        player.prepare();
        bars();
    }

    private void ask(String text, String code, boolean fatal) {
        if (isFinishing()) return;
        AlertDialog.Builder b = new AlertDialog.Builder(this).setMessage(code.isEmpty() ? text : text + "\n\n(" + code + ")")
            .setPositiveButton("Başka oynatıcıyla aç", (d, w) -> other())
            .setNegativeButton(fatal ? "Kapat" : "Devam et", (d, w) -> { if (fatal) finish(); });
        b.setCancelable(false).show();
    }

    private void other() {
        MediaItem m = player == null ? items.get(index) : player.getCurrentMediaItem();
        if (m == null || m.localConfiguration == null) return;
        Uri u = m.localConfiguration.uri;
        try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW).setDataAndType(u, "video/*"), "Oynatıcı seç")); finish(); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "Başka oynatıcı yok. VLC kurabilirsin.", Toast.LENGTH_LONG).show(); }
    }

    private void bars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) bars(); }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK || view == null) return super.dispatchKeyEvent(e);
        return view.dispatchKeyEvent(e) || super.dispatchKeyEvent(e);
    }
    private void keep() { if (player != null) { index = player.getCurrentMediaItemIndex(); position = player.getCurrentPosition(); Log.i("IptvO", "konum=" + position); } }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); keep(); b.putInt("i", index); b.putLong("p", position); }
    @Override protected void onStop() { super.onStop(); keep(); if (player != null) { view.setPlayer(null); player.release(); player = null; } }
}
