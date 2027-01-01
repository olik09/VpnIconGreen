package com.vpnicon.green;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class Swatch extends View {
    final int color;
    private final int ring;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path check = new Path();

    Swatch(Context c, int color, int ring) {
        super(c);
        this.color = color;
        this.ring = ring;
        setFocusable(true);
        setContentDescription(SettingsActivity.name(c, color));
    }

    @Override protected void onDraw(Canvas canvas) {
        float m = Math.min(getWidth(), getHeight());
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.scale(m / 48f, m / 48f);
        boolean named = color == Rules.ORIGINAL || color == Rules.TRANSPARENT;
        p.setColor(named ? ring : color);
        p.setStyle(Paint.Style.FILL);
        // Half a disc stands for the icon's own color, which is dark or light. A line through it stands for nothing.
        if (named) {
            if (color == Rules.ORIGINAL) canvas.drawArc(-15, -15, 15, 15, 90, 180, true, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2);
            canvas.drawCircle(0, 0, 15, p);
            if (color == Rules.TRANSPARENT) canvas.drawLine(-10.6f, 10.6f, 10.6f, -10.6f, p);
        } else {
            canvas.drawCircle(0, 0, isPressed() ? 14 : 16, p);
        }
        if (isSelected()) {
            p.setColor(ring);
            p.setStrokeWidth(2);
            p.setStyle(Paint.Style.STROKE);
            canvas.drawCircle(0, 0, 20, p);
            if (named) return;
            check.rewind();
            check.moveTo(-6, 0);
            check.lineTo(-2, 4);
            check.lineTo(6, -4);
            p.setColor(android.graphics.Color.luminance(color) > .35f ? 0xff10241f : 0xffffffff);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(2.4f);
            canvas.drawPath(check, p);
        }
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }
}
