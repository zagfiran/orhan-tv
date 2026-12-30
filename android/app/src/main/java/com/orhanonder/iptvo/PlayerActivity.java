package com.orhanonder.iptvo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.text.TextUtils;
import android.util.Log;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.ViewConfiguration;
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
import androidx.media3.ui.AspectRatioFrameLayout;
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

    private static final int[] MODES = {AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL};
    private static final String[] MODE_NAMES = {"Sığdır", "Büyüt", "Uzat"};
    private int mode;
    private TextView size, hint;
    private AudioManager audio;
    private ScaleGestureDetector pinch;
    private float downX, downY, startValue;
    private boolean swipe, tracking, pinching;
    private final Runnable hideHint = () -> hint.setVisibility(View.GONE);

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
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        tp.rightMargin = pad * 9;
        root.addView(title, tp);

        size = pill(pad, 16);
        size.setContentDescription("Görüntü boyutu");
        size.setOnClickListener(v -> { setMode((mode + 1) % MODES.length); view.showController(); });
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, pad * 3, Gravity.TOP | Gravity.END);
        sp.setMargins(0, pad / 2, pad * 2, 0);
        root.addView(size, sp);

        hint = pill(pad, 22);
        hint.setVisibility(View.GONE);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hp.topMargin = pad * 5;
        root.addView(hint, hp);

        view.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) v -> { title.setVisibility(v); size.setVisibility(v); });
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        pinch = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            float total;
            @Override public boolean onScaleBegin(ScaleGestureDetector d) { total = 1; return true; }
            @Override public boolean onScale(ScaleGestureDetector d) {
                total *= d.getScaleFactor();
                int want = total > 1.12f ? 1 : total < 0.9f ? 0 : mode;
                if (want != mode) { setMode(want); show(MODE_NAMES[want]); }
                return true;
            }
        });
        setMode(getSharedPreferences("iptvo", 0).getInt("ekran", 0) % MODES.length);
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

    private TextView pill(int pad, int sp) {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(sp);
        t.setGravity(Gravity.CENTER);
        t.setPadding(pad, pad / 2, pad, pad / 2);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xB0000000);
        g.setCornerRadius(pad * 2);
        t.setBackground(g);
        return t;
    }
    private void show(String s) {
        hint.setText(s);
        hint.setVisibility(View.VISIBLE);
        hint.removeCallbacks(hideHint);
        hint.postDelayed(hideHint, 800);
    }
    private void setMode(int m) {
        mode = m;
        view.setResizeMode(MODES[m]);
        size.setText(MODE_NAMES[m]);
        getSharedPreferences("iptvo", 0).edit().putInt("ekran", m).apply();
        Log.i("IptvO", "ekran=" + m);
    }

    /** Sağ yarıda dikey kaydırma ses, sol yarıda parlaklık; iki parmak görüntü boyutu. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (view == null) return super.dispatchTouchEvent(e);
        pinch.onTouchEvent(e);
        int w = view.getWidth(), h = view.getHeight();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY(); swipe = pinching = false;
                // Kenarlar sistem hareketlerine, alt bölüm ilerleme çubuğuna ayrılır
                tracking = downY > h * .07f && downY < h * (view.isControllerFullyVisible() ? .72f : .93f);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (!pinching) { pinching = true; swipe = tracking = false; cancel(e); }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pinching) return true;
                float dx = e.getX() - downX, dy = e.getY() - downY;
                int slop = ViewConfiguration.get(this).getScaledTouchSlop() * 2;
                if (tracking && !swipe) {
                    if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) tracking = false;
                    else if (Math.abs(dy) > slop) {
                        swipe = true;
                        downY = e.getY(); dy = 0;
                        startValue = downX > w / 2f ? volume() : Light.get(this);
                        cancel(e);
                    }
                }
                if (swipe) {
                    float v = Math.max(0, Math.min(1, startValue - dy / (h * .7f)));
                    if (downX > w / 2f) setVolume(v);
                    else { v = Light.set(this, v); show("Parlaklık %" + Math.round(v * 100)); }
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (swipe || pinching) {
                    if (swipe) Log.i("IptvO", downX > w / 2f ? "ses=" + volume() : "isik=" + Light.get(this));
                    swipe = pinching = false;
                    return true;
                }
                break;
            default:
                if (pinching) return true;
        }
        return super.dispatchTouchEvent(e);
    }
    private void cancel(MotionEvent e) {
        MotionEvent c = MotionEvent.obtain(e);
        c.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(c);
        c.recycle();
    }
    private float volume() { return audio.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC); }
    private void setVolume(float v) {
        try { audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0); }
        catch (SecurityException ignored) { } // Rahatsız Etme açıkken izin verilmeyebilir
        show("Ses %" + Math.round(v * 100));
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
