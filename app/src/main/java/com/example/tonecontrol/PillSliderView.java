package com.example.tonecontrol;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

public class PillSliderView extends View {

    public interface OnValueChangeListener {
        void onValueChanged(int value, boolean fromUser);
    }

    private int minValue = -16;
    private int maxValue = 16;
    private int currentValue = 0;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotInactivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF activeRect = new RectF();
    private final RectF inactiveRect = new RectF();
    private final RectF thumbRect = new Paint().getFontMetrics() == null ? new RectF() : new RectF();
    private final Path activePath = new Path();
    private final Path inactivePath = new Path();

    private float density;
    private OnValueChangeListener listener;

    public PillSliderView(Context context) {
        super(context);
        init();
    }

    public PillSliderView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PillSliderView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        trackPaint.setColor(0xFF1A1C23);
        activePaint.setColor(0xFFB7C6ED);
        thumbPaint.setColor(0xFFB7C6EF);
        dotInactivePaint.setColor(0xFF7D8292);
        dotActivePaint.setColor(0xFF23262F);
    }

    public void setRange(int min, int max) {
        this.minValue = min;
        this.maxValue = Math.max(min + 1, max);
        setValueInternal(currentValue, false);
    }

    public void setValue(int value) {
        setValueInternal(value, false);
    }

    public int getValue() {
        return currentValue;
    }

    public void setOnValueChangeListener(OnValueChangeListener listener) {
        this.listener = listener;
    }

    private void setValueInternal(int value, boolean fromUser) {
        int clamped = Math.max(minValue, Math.min(maxValue, value));
        boolean changed = (clamped != currentValue);
        currentValue = clamped;
        invalidate();
        if (changed && listener != null) {
            listener.onValueChanged(currentValue, fromUser);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredHeight = Math.round(38 * density);
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);
        int height;
        if (heightMode == MeasureSpec.EXACTLY) {
            height = heightSize;
        } else if (heightMode == MeasureSpec.AT_MOST) {
            height = Math.min(desiredHeight, heightSize);
        } else {
            height = desiredHeight;
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float padH = 8 * density;
        float trackHeight = 15 * density;
        float trackTop = (h - trackHeight) / 2f;
        float trackBottom = trackTop + trackHeight;
        float trackLeft = padH;
        float trackRight = w - padH;
        float outerRadius = trackHeight / 2f;
        float innerRadius = 3 * density;

        float thumbWidth = 4 * density;
        float thumbHeight = 34 * density;
        float thumbGap = 4.5f * density;

        float fraction = (float) (currentValue - minValue) / (float) (maxValue - minValue);
        fraction = Math.max(0f, Math.min(1f, fraction));

        float usableLeft = trackLeft + thumbWidth / 2f + 2 * density;
        float usableRight = trackRight - thumbWidth / 2f - 2 * density;
        float thumbCenterX = usableLeft + fraction * Math.max(1f, usableRight - usableLeft);

        float gapLeft = thumbCenterX - thumbWidth / 2f - thumbGap;
        float gapRight = thumbCenterX + thumbWidth / 2f + thumbGap;

        // Active track (left of thumb)
        if (gapLeft > trackLeft + 4 * density) {
            activeRect.set(trackLeft, trackTop, gapLeft, trackBottom);
            activePath.reset();
            float[] radii = new float[]{
                    outerRadius, outerRadius,
                    innerRadius, innerRadius,
                    innerRadius, innerRadius,
                    outerRadius, outerRadius
            };
            activePath.addRoundRect(activeRect, radii, Path.Direction.CW);
            canvas.drawPath(activePath, activePaint);
        }

        // Inactive track (right of thumb)
        if (gapRight < trackRight - 4 * density) {
            inactiveRect.set(gapRight, trackTop, trackRight, trackBottom);
            inactivePath.reset();
            float[] radii = new float[]{
                    innerRadius, innerRadius,
                    outerRadius, outerRadius,
                    outerRadius, outerRadius,
                    innerRadius, innerRadius
            };
            inactivePath.addRoundRect(inactiveRect, radii, Path.Direction.CW);
            canvas.drawPath(inactivePath, trackPaint);
        }

        // Step dots along the track (every 8 dB: 5 dots for [-16..16], 3 dots for [-16..0])
        int spanDb = maxValue - minValue;
        int tickCount = (spanDb >= 32) ? 5 : 3;
        float dotRadius = 1.8f * density;
        float dotY = h / 2f;
        float dotMargin = outerRadius;
        float dotSpan = Math.max(1f, (trackRight - dotMargin) - (trackLeft + dotMargin));

        for (int i = 0; i < tickCount; i++) {
            float t = (float) i / (float) (tickCount - 1);
            float dotX = (trackLeft + dotMargin) + t * dotSpan;
            if (dotX < gapLeft - 2 * density) {
                canvas.drawCircle(dotX, dotY, dotRadius, dotActivePaint);
            } else if (dotX > gapRight + 2 * density) {
                canvas.drawCircle(dotX, dotY, dotRadius, dotInactivePaint);
            }
        }

        // Vertical pill thumb
        float thumbTop = (h - thumbHeight) / 2f;
        float thumbBottom = thumbTop + thumbHeight;
        thumbRect.set(
                thumbCenterX - thumbWidth / 2f,
                thumbTop,
                thumbCenterX + thumbWidth / 2f,
                thumbBottom
        );
        float thumbRadius = thumbWidth / 2f;
        canvas.drawRoundRect(thumbRect, thumbRadius, thumbRadius, thumbPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            updateFromTouch(event.getX());
            return true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            updateFromTouch(event.getX());
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(false);
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    private void updateFromTouch(float x) {
        float w = getWidth();
        float padH = 8 * density;
        float thumbWidth = 4 * density;
        float trackLeft = padH + thumbWidth / 2f + 2 * density;
        float trackRight = w - padH - thumbWidth / 2f - 2 * density;
        float span = Math.max(1f, trackRight - trackLeft);
        float fraction = (x - trackLeft) / span;
        fraction = Math.max(0f, Math.min(1f, fraction));
        int newValue = minValue + Math.round(fraction * (maxValue - minValue));
        setValueInternal(newValue, true);
    }
}
