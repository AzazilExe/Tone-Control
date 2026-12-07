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
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final RectF activeRect = new RectF();
    private final RectF thumbRect = new RectF();
    private final Path clipPath = new Path();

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
        trackPaint.setColor(0xFF262833);
        activePaint.setColor(0xFFBAC6F5);
        thumbPaint.setColor(0xFFDDE3FF);
        dotPaint.setColor(0xFF9EA3B5);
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

        float padH = 6 * density;
        float trackHeight = 24 * density;
        float trackTop = (h - trackHeight) / 2f;
        float trackBottom = trackTop + trackHeight;
        float trackLeft = padH;
        float trackRight = w - padH;
        float trackWidth = Math.max(1f, trackRight - trackLeft);
        float trackRadius = trackHeight / 2f;

        float thumbWidth = 4 * density;
        float thumbHeight = 34 * density;
        float thumbGap = 3 * density;

        float fraction = (float) (currentValue - minValue) / (float) (maxValue - minValue);
        fraction = Math.max(0f, Math.min(1f, fraction));

        float usableLeft = trackLeft + thumbWidth / 2f + 2 * density;
        float usableRight = trackRight - thumbWidth / 2f - 2 * density;
        float thumbCenterX = usableLeft + fraction * Math.max(1f, usableRight - usableLeft);

        // Background track
        trackRect.set(trackLeft, trackTop, trackRight, trackBottom);
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, trackPaint);

        // Active track clipped to rounded track shape, stopping just before thumb
        float activeEnd = Math.max(trackLeft, thumbCenterX - thumbWidth / 2f - thumbGap);
        if (activeEnd > trackLeft + 2 * density) {
            canvas.save();
            clipPath.reset();
            clipPath.addRoundRect(trackRect, trackRadius, trackRadius, Path.Direction.CW);
            canvas.clipPath(clipPath);
            float activeRadius = 6 * density;
            activeRect.set(trackLeft, trackTop, activeEnd, trackBottom);
            canvas.drawRoundRect(activeRect, activeRadius, activeRadius, activePaint);
            canvas.restore();
        }

        // Subtle end dot on right side if thumb is not covering it
        float dotX = trackRight - 8 * density;
        float dotY = h / 2f;
        if (thumbCenterX + thumbWidth / 2f + 4 * density < dotX) {
            canvas.drawCircle(dotX, dotY, 2.2f * density, dotPaint);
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
        float padH = 6 * density;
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
