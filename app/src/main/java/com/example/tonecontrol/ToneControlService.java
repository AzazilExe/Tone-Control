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
import android.media.audiofx.Equalizer;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.SparseArray;

import java.util.Arrays;

public class ToneControlService extends Service {

    private static final String CHANNEL_ID = "tc_ch";
    private static final int NOTIFICATION_ID = 1001;
    public static final String EXTRA_FORWARDED_ACTION = "a";

    private static final int STEREO_CHANNELS = 2;
    private static final int CHANNEL_LEFT_INDEX = 0;
    private static final int CHANNEL_RIGHT_INDEX = 1;

    private static final float MBC_ATTACK_MS = 1.0f;
    private static final float MBC_RELEASE_MS = 60.0f;
    private static final float MBC_LIMIT_RATIO = 20.0f;
    private static final float MBC_BYPASS_RATIO = 1.0f;

    private static final int GAIN_OFFSET_DB = 100;  // +100 dB offset
    private static final int BAND_OFFSET_DB = -100; // -100 dB offset

    private static final SparseArray<DynamicsProcessing> dpSessions = new SparseArray<>(1);
    private static final SparseArray<Equalizer> eqSessions = new SparseArray<>(0);
    private static final byte[] stateBuf = new byte[14];
    private static final byte[] lastAppliedBuf = new byte[14];
    private static boolean hasApplied = false;

    private BroadcastReceiver dynamicAudioReceiver;
    private AudioTrack silentTrack;
    private boolean foregroundStarted = false;

    public static void startOrUpdateService(Context context, Intent sourceIntent) {
        Intent serviceIntent = new Intent(context.getApplicationContext(), ToneControlService.class);
        if (sourceIntent != null) {
            serviceIntent.putExtra(EXTRA_FORWARDED_ACTION, sourceIntent.getAction());
            if (sourceIntent.hasExtra(AudioEffect.EXTRA_AUDIO_SESSION)) {
                serviceIntent.putExtra(
                        AudioEffect.EXTRA_AUDIO_SESSION,
                        sourceIntent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                );
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.getApplicationContext().startForegroundService(serviceIntent);
            } else {
                context.getApplicationContext().startService(serviceIntent);
            }
        } catch (Exception ignored) {
            try {
                context.getApplicationContext().startService(serviceIntent);
            } catch (Exception ignoredFallback) {}
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundSilent();
        startSilentKeepAliveTrack();
        registerDynamicAudioSessionReceiver();
        ensureSessionInitialized(0);
        applyFromStorage(this, true);
        applyBackgroundLowestPriority();
    }

    private void applyBackgroundLowestPriority() {
        // Lower all native/Java thread TIDs belonging to this process (no su/external binary)
        try {
            String[] tids = new java.io.File("/proc/self/task").list();
            if (tids != null) {
                for (String s : tids) {
                    try {
                        int tid = Integer.parseInt(s);
                        android.os.Process.setThreadPriority(tid, android.os.Process.THREAD_PRIORITY_LOWEST);
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {}
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_LOWEST);
            ThreadGroup g = Thread.currentThread().getThreadGroup();
            while (g != null && g.getParent() != null) {
                g = g.getParent();
            }
            if (g != null) {
                Thread[] arr = new Thread[g.activeCount() + 8];
                int n = g.enumerate(arr, true);
                for (int i = 0; i < n; i++) {
                    if (arr[i] != null) {
                        try { arr[i].setPriority(Thread.MIN_PRIORITY); } catch (Exception ignored) {}
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!foregroundStarted) {
            startForegroundSilent();
        }
        if (silentTrack == null) {
            startSilentKeepAliveTrack();
        }
        boolean force = false;
        if (intent != null) {
            String action = intent.getStringExtra(EXTRA_FORWARDED_ACTION);
            int sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0);
            if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(action) && sessionId != 0) {
                ensureSessionInitialized(sessionId);
                force = true;
            } else if (AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION.equals(action) && sessionId != 0) {
                releaseSession(sessionId);
            }
        }
        applyFromStorage(this, force);
        applyBackgroundLowestPriority();
        return START_STICKY;
    }

    private void startSilentKeepAliveTrack() {
        try {
            // Native output rate avoids continuous AudioFlinger resampling CPU overhead
            int sampleRate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
            if (sampleRate < 8000) sampleRate = 8000;
            int minBytes = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
            );
            int bufBytes = Math.max(minBytes, 1600);
            if ((bufBytes & 1) != 0) bufBytes++;
            byte[] silence = new byte[bufBytes];

            AudioTrack track;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build();

                AudioFormat fmt = new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build();

                track = new AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(fmt)
                        .setBufferSizeInBytes(bufBytes)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build();
            } else {
                track = new AudioTrack(
                        AudioManager.STREAM_MUSIC,
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufBytes,
                        AudioTrack.MODE_STATIC
                );
            }

            track.write(silence, 0, bufBytes);
            track.setLoopPoints(0, bufBytes / 2, -1);
            track.play();
            silentTrack = track;
        } catch (Exception ignored) {
            silentTrack = null;
        }
    }

    private void stopSilentKeepAliveTrack() {
        if (silentTrack != null) {
            try {
                silentTrack.stop();
                silentTrack.release();
            } catch (Exception ignored) {}
            silentTrack = null;
        }
    }

    private void startForegroundSilent() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "Tone Control",
                        NotificationManager.IMPORTANCE_MIN
                );
                channel.setSound(null, null);
                channel.enableVibration(false);
                channel.enableLights(false);
                channel.setShowBadge(false);
                channel.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
                nm.createNotificationChannel(channel);
            }

            Intent launchIntent = new Intent().setClassName(this, "com.example.tonecontrol.MainActivity");
            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                piFlags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent contentIntent = PendingIntent.getActivity(this, 0, launchIntent, piFlags);

            Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    ? new Notification.Builder(this, CHANNEL_ID)
                    : new Notification.Builder(this);

            builder.setSmallIcon(android.R.drawable.ic_media_ff)
                    .setContentTitle(getString(R.string.app_name))
                    .setContentText("EQ Active")
                    .setContentIntent(contentIntent)
                    .setOngoing(true);

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                builder.setPriority(Notification.PRIORITY_MIN);
            }

            Notification notification = builder.build();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                );
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            foregroundStarted = true;
        } catch (Exception ignored) {}
    }

    private void registerDynamicAudioSessionReceiver() {
        if (dynamicAudioReceiver != null) {
            return;
        }
        dynamicAudioReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null) return;
                String action = intent.getAction();
                int sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0);
                if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(action) && sessionId != 0) {
                    ensureSessionInitialized(sessionId);
                    applyFromStorage(context, true);
                } else if (AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION.equals(action) && sessionId != 0) {
                    releaseSession(sessionId);
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        filter.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(dynamicAudioReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(dynamicAudioReceiver, filter);
        }
    }

    public static synchronized void ensureSessionInitialized(int sessionId) {
        if (dpSessions.get(sessionId) != null || eqSessions.get(sessionId) != null) {
            return;
        }
        DynamicsProcessing dp = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                DynamicsProcessing.Config.Builder builder = new DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        STEREO_CHANNELS,
                        true, ToneConfig.BAND_COUNT,
                        true, ToneConfig.BAND_COUNT,
                        false, 0,
                        false
                );
                dp = new DynamicsProcessing(Integer.MAX_VALUE, sessionId, builder.build());
                dp.setEnabled(true);
                dpSessions.put(sessionId, dp);
            } catch (Exception ignored) {
                dp = null;
            }
        }

        if (dp == null) {
            try {
                Equalizer eq = new Equalizer(Integer.MAX_VALUE, sessionId);
                eq.setEnabled(true);
                eqSessions.put(sessionId, eq);
            } catch (Exception ignored) {}
        }
    }

    public static synchronized void releaseSession(int sessionId) {
        if (sessionId == 0) return;
        DynamicsProcessing dp = dpSessions.get(sessionId);
        if (dp != null) {
            try { dp.release(); } catch (Exception ignored) {}
            dpSessions.remove(sessionId);
        }
        Equalizer eq = eqSessions.get(sessionId);
        if (eq != null) {
            try { eq.release(); } catch (Exception ignored) {}
            eqSessions.remove(sessionId);
        }
    }

    public static synchronized void applyFromStorage(Context context, boolean force) {
        ensureSessionInitialized(0);
        ToneConfig.load(context, stateBuf);
        if (!force && hasApplied && Arrays.equals(stateBuf, lastAppliedBuf)) {
            return;
        }
        System.arraycopy(stateBuf, 0, lastAppliedBuf, 0, 14);
        hasApplied = true;
        applyToneToAllSessions(stateBuf);
    }

    private static void applyToneToAllSessions(byte[] sBuf) {
        int masterGainL = ToneConfig.clampDb(sBuf[10]) + GAIN_OFFSET_DB;
        int masterGainR = ToneConfig.clampDb(sBuf[11]) + GAIN_OFFSET_DB;
        int clampedThresholdL = ToneConfig.clampCeilingDb(sBuf[12]);
        int clampedThresholdR = ToneConfig.clampCeilingDb(sBuf[13]);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            float ratioL = (clampedThresholdL < 0) ? MBC_LIMIT_RATIO : MBC_BYPASS_RATIO;
            float ratioR = (clampedThresholdR < 0) ? MBC_LIMIT_RATIO : MBC_BYPASS_RATIO;
            int monoThreshold = Math.min(clampedThresholdL, clampedThresholdR);
            float monoRatio = (monoThreshold < 0) ? MBC_LIMIT_RATIO : MBC_BYPASS_RATIO;

            for (int s = 0; s < dpSessions.size(); s++) {
                DynamicsProcessing dp = dpSessions.valueAt(s);
                if (dp != null) {
                    try {
                        dp.setEnabled(true);
                        int chCount = dp.getChannelCount();

                        if (chCount >= STEREO_CHANNELS) {
                            dp.setInputGainbyChannel(CHANNEL_LEFT_INDEX, (float) masterGainL);
                            dp.setInputGainbyChannel(CHANNEL_RIGHT_INDEX, (float) masterGainR);
                        } else {
                            dp.setInputGainAllChannelsTo((masterGainL + masterGainR) / 2.0f);
                        }

                        for (int i = 0; i < ToneConfig.BAND_COUNT; i++) {
                            float cutoff = ToneConfig.BAND_CUTOFF_HZ[i];
                            float gL = (float) (ToneConfig.clampDb(sBuf[i]) + BAND_OFFSET_DB);
                            float gR = (float) (ToneConfig.clampDb(sBuf[ToneConfig.BAND_COUNT + i]) + BAND_OFFSET_DB);
                            if (chCount >= STEREO_CHANNELS) {
                                dp.setPreEqBandByChannelIndex(CHANNEL_LEFT_INDEX, i, new DynamicsProcessing.EqBand(true, cutoff, gL));
                                dp.setPreEqBandByChannelIndex(CHANNEL_RIGHT_INDEX, i, new DynamicsProcessing.EqBand(true, cutoff, gR));
                                dp.setMbcBandByChannelIndex(CHANNEL_LEFT_INDEX, i, new DynamicsProcessing.MbcBand(
                                        true, cutoff, MBC_ATTACK_MS, MBC_RELEASE_MS, ratioL, (float) clampedThresholdL,
                                        0f, -96f, 1f, 0f, 0f));
                                dp.setMbcBandByChannelIndex(CHANNEL_RIGHT_INDEX, i, new DynamicsProcessing.MbcBand(
                                        true, cutoff, MBC_ATTACK_MS, MBC_RELEASE_MS, ratioR, (float) clampedThresholdR,
                                        0f, -96f, 1f, 0f, 0f));
                            } else {
                                dp.setPreEqBandAllChannelsTo(i, new DynamicsProcessing.EqBand(true, cutoff, (gL + gR) / 2.0f));
                                dp.setMbcBandAllChannelsTo(i, new DynamicsProcessing.MbcBand(
                                        true, cutoff, MBC_ATTACK_MS, MBC_RELEASE_MS, monoRatio, (float) monoThreshold,
                                        0f, -96f, 1f, 0f, 0f));
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }
        }

        int avgMasterDb = Math.round((masterGainL + masterGainR) / 2.0f);
        for (int s = 0; s < eqSessions.size(); s++) {
            Equalizer eq = eqSessions.valueAt(s);
            if (eq != null) {
                try {
                    eq.setEnabled(true);
                    short numBands = eq.getNumberOfBands();
                    short[] range = eq.getBandLevelRange();
                    for (short b = 0; b < numBands; b++) {
                        float centerHz = eq.getCenterFreq(b) / 1000.0f;
                        int mappedIdx = mapFreqToBandIndex(centerHz);
                        int bandL = ToneConfig.clampDb(sBuf[mappedIdx]) + BAND_OFFSET_DB;
                        int bandR = ToneConfig.clampDb(sBuf[ToneConfig.BAND_COUNT + mappedIdx]) + BAND_OFFSET_DB;
                        int avgDb = Math.round((bandL + bandR) / 2.0f) + avgMasterDb;
                        eq.setBandLevel(b, (short) Math.max(range[0], Math.min(range[1], avgDb * 100)));
                    }
                } catch (Exception ignored) {}
            }
        }
    }

    private static int mapFreqToBandIndex(float hz) {
        for (int i = 0; i < ToneConfig.BAND_COUNT; i++) {
            if (hz <= ToneConfig.BAND_CUTOFF_HZ[i]) return i;
        }
        return ToneConfig.BAND_COUNT - 1;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        applyFromStorage(this, false);
        scheduleRestart();
    }

    @Override
    public void onDestroy() {
        stopSilentKeepAliveTrack();
        if (dynamicAudioReceiver != null) {
            try { unregisterReceiver(dynamicAudioReceiver); } catch (Exception ignored) {}
            dynamicAudioReceiver = null;
        }
        hasApplied = false;
        scheduleRestart();
        super.onDestroy();
    }

    private void scheduleRestart() {
        try {
            Intent restartIntent = new Intent(getApplicationContext(), ToneControlService.class);
            restartIntent.setPackage(getPackageName());
            int flags = PendingIntent.FLAG_ONE_SHOT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    ? PendingIntent.getForegroundService(getApplicationContext(), 1, restartIntent, flags)
                    : PendingIntent.getService(getApplicationContext(), 1, restartIntent, flags);
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                am.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 500, pi);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
