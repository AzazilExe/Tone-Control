package com.example.tonecontrol;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

final class Ui {

    static final int BG_SCREEN = 0xFF18191E;
    static final int BG_BACK = 0xFF20232C;
    static final int BG_CARD = 0xFF23262F;
    static final int BG_CARD_SEL = 0xFF445374;
    static final int BG_CH_PILL = 0xFF292C33;
    static final int BG_PILL = 0xFF1D2027;
    static final int BG_PILL_ACT = 0xFF363B4F;
    static final int BG_FAB = 0xFF465373;
    static final int BG_DLG = 0xFF1B1E27;
    static final int BG_DLG_DIS = 0xFF2F323B;
    static final int ACCENT = 0xFFB9C5EF;
    static final int CH_DARK = 0xFF2F3146;
    static final int TEXT_PRI = 0xFFECEEF4;
    static final int TEXT_SEC = 0xFF9EA3B5;
    static final int TEXT_CH_OFF = 0xFF8E93A4;
    static final int TEXT_PILL_ACT = 0xFFD9E2FF;
    static final int TEXT_DANGER = 0xFFE58B88;

    static final int IC_BACK = 0;
    static final int IC_EQ_BARS = 1;
    static final int IC_CHEVRON = 2;
    static final int IC_PRESET_BARS = 4;
    static final int IC_MORE = 5;
    static final int IC_CHECK = 6;
    static final int IC_ADD = 7;
    static final int IC_EDIT = 8;
    static final int IC_DELETE = 9;
    static final int IC_SWAP = 10;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable rect(Context c, int fill, float rDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(rDp * c.getResources().getDisplayMetrics().density);
        return d;
    }

    static GradientDrawable outline(Context c, int stroke, float strokeDp, float rDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0);
        float s = c.getResources().getDisplayMetrics().density;
        d.setStroke(Math.round(strokeDp * s), stroke);
        d.setCornerRadius(rDp * s);
        return d;
    }

    static GradientDrawable oval(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    static View space(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(new ViewGroup.LayoutParams(1, dp(c, hDp)));
        return v;
    }

    static Drawable icon(int type, int color) {
        return new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();

            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                float s = Math.min(b.width(), b.height()) / 24f;
                if (s <= 0) return;
                canvas.save();
                canvas.translate(b.left, b.top);
                canvas.scale(s, s);
                p.setColor(color);

                if (type == IC_BACK) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2.2f);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    path.reset();
                    path.moveTo(19, 12);
                    path.lineTo(5, 12);
                    path.moveTo(11, 6);
                    path.lineTo(5, 12);
                    path.lineTo(11, 18);
                    canvas.drawPath(path, p);
                } else if (type == IC_EQ_BARS) {
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawRect(3.5f, 9, 5.5f, 15, p);
                    canvas.drawRect(7.5f, 5, 9.5f, 19, p);
                    canvas.drawRect(11.5f, 7, 13.5f, 17, p);
                    canvas.drawRect(15.5f, 4, 17.5f, 20, p);
                    canvas.drawRect(19.5f, 9, 21.5f, 15, p);
                } else if (type == IC_CHEVRON) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2f);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    path.reset();
                    path.moveTo(9, 6);
                    path.lineTo(15, 12);
                    path.lineTo(9, 18);
                    canvas.drawPath(path, p);

                } else if (type == IC_PRESET_BARS) {
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawRect(4, 9, 20, 11, p);
                    canvas.drawRect(4, 13, 20, 15, p);
                } else if (type == IC_MORE) {
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(12, 6, 1.6f, p);
                    canvas.drawCircle(12, 12, 1.6f, p);
                    canvas.drawCircle(12, 18, 1.6f, p);
                } else if (type == IC_CHECK) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2.2f);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    path.reset();
                    path.moveTo(5, 12.5f);
                    path.lineTo(9.5f, 17);
                    path.lineTo(19, 7.5f);
                    canvas.drawPath(path, p);
                } else if (type == IC_ADD) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2.2f);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    canvas.drawLine(12, 5, 12, 19, p);
                    canvas.drawLine(5, 12, 19, 12, p);
                } else if (type == IC_EDIT) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(1.9f);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    path.reset();
                    path.moveTo(4, 20);
                    path.lineTo(4, 16.5f);
                    path.lineTo(16.5f, 4);
                    path.lineTo(20, 7.5f);
                    path.lineTo(7.5f, 20);
                    path.close();
                    canvas.drawPath(path, p);
                } else if (type == IC_DELETE) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(1.9f);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    canvas.drawLine(5, 6, 19, 6, p);
                    canvas.drawLine(9, 6, 9, 4, p);
                    canvas.drawLine(9, 4, 15, 4, p);
                    canvas.drawLine(15, 4, 15, 6, p);
                    canvas.drawRect(7, 6, 17, 20, p);
                } else if (type == IC_SWAP) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2f);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    path.reset();
                    path.moveTo(5, 9);
                    path.lineTo(19, 9);
                    path.moveTo(15, 5);
                    path.lineTo(19, 9);
                    path.lineTo(15, 13);
                    path.moveTo(19, 15);
                    path.lineTo(5, 15);
                    path.moveTo(9, 11);
                    path.lineTo(5, 15);
                    path.lineTo(9, 19);
                    canvas.drawPath(path, p);
                }
                canvas.restore();
            }

            @Override
            public void setAlpha(int alpha) { p.setAlpha(alpha); }

            @Override
            public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }

            @Override
            public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }
}
