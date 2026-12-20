package com.example.tonecontrol;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.DynamicsProcessing;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.SparseArray;

public class ToneControlService extends Service {

    private static final String CH = "tc";
    private static final int GAIN_OFFSET = 100;
    private static final int BAND_OFFSET = -100;

    private static final SparseArray<DynamicsProcessing> dpSessions = new SparseArray<>(1);
    private static final byte[] stateBuf = new byte[14];

    private BroadcastReceiver rx;
    private AudioTrack silent;

    public static void startOrUpdateService(Context c, Intent src) {
        Context app = c.getApplicationContext();
        Intent i = new Intent(app, ToneControlService.class);
        if (src != null) {
            i.putExtra("a", src.getAction());
            if (src.hasExtra(AudioEffect.EXTRA_AUDIO_SESSION)) {
                i.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, src.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0));
            }
        }
        try {
            app.startForegroundService(i);
        } catch (Exception ignored) {
            try { app.startService(i); } catch (Exception ignored2) {}
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startFg();
        startSilence();
        regRx();
        applyFromStorage(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (silent == null) startSilence();
        if (intent != null) {
            String act = intent.getStringExtra("a");
            int sid = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0);
            if (sid != 0) {
                if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(act)) {
                    ensureSession(sid);
                } else if (AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION.equals(act)) {
                    releaseSession(sid);
                }
            }
        }
        applyFromStorage(this);
        return START_STICKY;
    }

    private void startSilence() {
        try {
            int sr = Math.max(8000, AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC));
            int buf = Math.max(AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), 1600);
            if ((buf & 1) != 0) buf++;
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(buf)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
            t.write(new byte[buf], 0, buf);
            t.setLoopPoints(0, buf / 2, -1);
            t.play();
            silent = t;
        } catch (Exception ignored) {
            silent = null;
        }
    }

    private void startFg() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel ch = new NotificationChannel(CH, "Tone Control", NotificationManager.IMPORTANCE_MIN);
                ch.setSound(null, null);
                ch.setShowBadge(false);
                ch.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
                nm.createNotificationChannel(ch);
            }
            PendingIntent pi = PendingIntent.getActivity(this, 0,
                    new Intent().setClassName(this, "com.example.tonecontrol.MainActivity"),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(this, CH)
                    .setSmallIcon(android.R.drawable.ic_media_ff)
                    .setContentTitle(getString(R.string.app_name))
                    .setContentText("EQ Active")
                    .setContentIntent(pi)
                    .setOngoing(true)
                    .build();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(1, n);
            }
        } catch (Exception ignored) {}
    }

    private void regRx() {
        if (rx != null) return;
        rx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                if (i == null) return;
                String act = i.getAction();
                int sid = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0);
                if (sid == 0) return;
                if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(act)) {
                    ensureSession(sid);
                    applyFromStorage(c);
                } else if (AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION.equals(act)) {
                    releaseSession(sid);
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        f.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(rx, f, RECEIVER_EXPORTED);
        } else {
            registerReceiver(rx, f);
        }
    }

    private static synchronized void ensureSession(int sid) {
        if (dpSessions.get(sid) != null) return;
        try {
            DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, true, ToneConfig.BAND_COUNT, true, ToneConfig.BAND_COUNT, false, 0, false).build();
            DynamicsProcessing dp = new DynamicsProcessing(Integer.MAX_VALUE, sid, cfg);
            dp.setEnabled(true);
            dpSessions.put(sid, dp);
        } catch (Exception ignored) {}
    }

    private static synchronized void releaseSession(int sid) {
        if (sid == 0) return;
        DynamicsProcessing dp = dpSessions.get(sid);
        if (dp != null) {
            try { dp.release(); } catch (Exception ignored) {}
            dpSessions.remove(sid);
        }
    }

    public static synchronized void applyFromStorage(Context c) {
        ensureSession(0);
        ToneConfig.load(c, stateBuf);
        int gL = ToneConfig.clampDb(stateBuf[10]) + GAIN_OFFSET;
        int gR = ToneConfig.clampDb(stateBuf[11]) + GAIN_OFFSET;
        int tL = ToneConfig.clampCeilingDb(stateBuf[12]);
        int tR = ToneConfig.clampCeilingDb(stateBuf[13]);
        float rL = tL < 0 ? 20f : 1f;
        float rR = tR < 0 ? 20f : 1f;
        int tm = Math.min(tL, tR);
        float rm = tm < 0 ? 20f : 1f;

        for (int s = 0; s < dpSessions.size(); s++) {
            DynamicsProcessing dp = dpSessions.valueAt(s);
            if (dp == null) continue;
            try {
                dp.setEnabled(true);
                int ch = dp.getChannelCount();
                if (ch >= 2) {
                    dp.setInputGainbyChannel(0, gL);
                    dp.setInputGainbyChannel(1, gR);
                } else {
                    dp.setInputGainAllChannelsTo((gL + gR) * 0.5f);
                }
                for (int i = 0; i < ToneConfig.BAND_COUNT; i++) {
                    float hz = ToneConfig.BAND_CUTOFF_HZ[i];
                    float bL = ToneConfig.clampDb(stateBuf[i]) + BAND_OFFSET;
                    float bR = ToneConfig.clampDb(stateBuf[ToneConfig.BAND_COUNT + i]) + BAND_OFFSET;
                    if (ch >= 2) {
                        dp.setPreEqBandByChannelIndex(0, i, new DynamicsProcessing.EqBand(true, hz, bL));
                        dp.setPreEqBandByChannelIndex(1, i, new DynamicsProcessing.EqBand(true, hz, bR));
                        dp.setMbcBandByChannelIndex(0, i, new DynamicsProcessing.MbcBand(true, hz, 1f, 60f, rL, tL, 0f, -96f, 1f, 0f, 0f));
                        dp.setMbcBandByChannelIndex(1, i, new DynamicsProcessing.MbcBand(true, hz, 1f, 60f, rR, tR, 0f, -96f, 1f, 0f, 0f));
                    } else {
                        dp.setPreEqBandAllChannelsTo(i, new DynamicsProcessing.EqBand(true, hz, (bL + bR) * 0.5f));
                        dp.setMbcBandAllChannelsTo(i, new DynamicsProcessing.MbcBand(true, hz, 1f, 60f, rm, tm, 0f, -96f, 1f, 0f, 0f));
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void onTaskRemoved(Intent root) {
        super.onTaskRemoved(root);
        applyFromStorage(this);
        restart();
    }

    @Override
    public void onDestroy() {
        if (silent != null) {
            try { silent.stop(); silent.release(); } catch (Exception ignored) {}
            silent = null;
        }
        if (rx != null) {
            try { unregisterReceiver(rx); } catch (Exception ignored) {}
            rx = null;
        }
        restart();
        super.onDestroy();
    }

    private void restart() {
        try {
            Intent i = new Intent(getApplicationContext(), ToneControlService.class).setPackage(getPackageName());
            PendingIntent pi = PendingIntent.getForegroundService(getApplicationContext(), 1, i,
                    PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am != null) am.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 500, pi);
        } catch (Exception ignored) {}
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
