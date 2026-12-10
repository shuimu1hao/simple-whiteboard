package com.dsh.whiteboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.MotionEvent;
import android.view.View;

/**
 * HSV 色轮：角度=色相，半径=饱和度，亮度由外部滑块控制。
 * 色盘用 Shader 一次性渲染进缓存位图，触摸只移动选色圈。
 */
public class ColorWheelView extends View {

    public interface OnColorChanged { void onChange(int color); }

    public OnColorChanged listener;

    private float hue = 0, sat = 0, val = 1;
    private Bitmap cache;
    private float cx, cy, r;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ColorWheelView(Context c) {
        super(c);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        cx = w / 2f;
        cy = h / 2f;
        r = Math.min(w, h) / 2f - 6;
        if (r <= 0) return;
        cache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(cache);
        int[] hues = new int[13];
        for (int i = 0; i <= 12; i++)
            hues[i] = Color.HSVToColor(new float[]{i * 30f, 100f, 100f});
        paint.setShader(new SweepGradient(cx, cy, hues, null));
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(new RadialGradient(cx, cy, r, 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (cache != null) c.drawBitmap(cache, 0, 0, null);
        // 选色圈
        double ang = Math.toRadians(hue);
        float sx = cx + (float) Math.cos(ang) * sat * r;
        float sy = cy + (float) Math.sin(ang) * sat * r;
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFF000000);
        paint.setStrokeWidth(5f);
        c.drawCircle(sx, sy, 14f, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setStrokeWidth(3f);
        c.drawCircle(sx, sy, 14f, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (r <= 0) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                float dx = e.getX() - cx, dy = e.getY() - cy;
                hue = (float) ((Math.toDegrees(Math.atan2(dy, dx)) + 360) % 360);
                sat = Math.min(1f, (float) Math.sqrt(dx * dx + dy * dy) / r);
                invalidate();
                notifyChange();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void notifyChange() {
        if (listener != null) listener.onChange(getColor());
    }

    public void setColor(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hue = hsv[0];
        sat = hsv[1];
        val = hsv[2];
        invalidate();
    }

    public void setValue(float v) {
        val = Math.max(0, Math.min(1, v));
        notifyChange();
    }

    public float getValue() {
        return val;
    }

    public int getColor() {
        return Color.HSVToColor(new float[]{hue, sat * 100f, val * 100f});
    }
}
