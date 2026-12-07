package com.example.tonecontrol;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

final class ToneConfig {

    static final int BAND_COUNT = 5;
    static final int MIN_DB = -16;
    static final int MAX_DB = 16;
    static final int MIN_CEILING_DB = -16;
    static final int MAX_CEILING_DB = 0;
    static final float[] BAND_CUTOFF_HZ = {60f, 256f, 1095f, 4680f, 20000f};
    private static final String FILE_NAME = "eq.dat";

    static int clampDb(int v) {
        return Math.max(MIN_DB, Math.min(MAX_DB, v));
    }

    static int clampCeilingDb(int v) {
        return Math.max(MIN_CEILING_DB, Math.min(MAX_CEILING_DB, v));
    }

    static void save(Context c, int[] gL, int[] gR, int mgL, int mgR, int cdL, int cdR) {
        byte[] buf = new byte[14];
        for (int i = 0; i < BAND_COUNT; i++) {
            buf[i] = (byte) clampDb(gL[i]);
            buf[BAND_COUNT + i] = (byte) clampDb(gR[i]);
        }
        buf[10] = (byte) clampDb(mgL);
        buf[11] = (byte) clampDb(mgR);
        buf[12] = (byte) clampCeilingDb(cdL);
        buf[13] = (byte) clampCeilingDb(cdR);
        try (FileOutputStream fos = new FileOutputStream(new File(c.getFilesDir(), FILE_NAME))) {
            fos.write(buf);
        } catch (Exception ignored) {}
    }

    static void load(Context c, byte[] out14) {
        File f = new File(c.getFilesDir(), FILE_NAME);
        if (!f.exists()) return;
        try (FileInputStream fis = new FileInputStream(f)) {
            int n = 0;
            while (n < 14) {
                int r = fis.read(out14, n, 14 - n);
                if (r <= 0) break;
                n += r;
            }
        } catch (Exception ignored) {}
    }
}
