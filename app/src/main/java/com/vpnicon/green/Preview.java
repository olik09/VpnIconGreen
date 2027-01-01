package com.vpnicon.green;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Two example status bar ends, independent of the phone's real connection. */
final class Preview extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path fan = new Path();
    private final int via;
    private int ink;
    private boolean night, connected;
    private Rules rules = Rules.DEFAULTS;

    Preview(Context c, int via) {
        super(c);
        this.via = via;
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    void show(Rules rules, boolean night, boolean connected, int ink) {
        this.rules = rules;
        this.night = night;
        this.connected = connected;
        this.ink = ink;
        invalidate();
    }

    private int color(int kind) {
        int tint = rules.tint(kind, connected ? via : 0, night);
        return tint == 0 ? ink : tint;
    }

    /** Uses the gradient, if there is one, for an icon that takes up this area. */
    private void area(float left, float top, float right, float bottom) {
        p.setShader(null);
        if (!connected || !rules.gradient() || !rules.enabled(via)) return;
        int first = rules.color(night), second = rules.second(night);
        if (second == Rules.ORIGINAL) second = ink;
        else if (second == Rules.TRANSPARENT) second = first & 0xffffff;
        float from = rules.fadeStart(), to = rules.fadeEnd(), w = right - left, h = bottom - top;
        p.setShader(rules.upward()
            ? new LinearGradient(0, bottom - h * from, 0, bottom - h * to, first, second, Shader.TileMode.CLAMP)
            : new LinearGradient(left + w * from, 0, left + w * to, 0, first, second, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float scale = Math.min(getWidth() / 142f, getHeight() / 32f);
        c.translate(getWidth() - 142 * scale, (getHeight() - 32 * scale) / 2);
        c.scale(scale, scale);
        p.setStyle(Paint.Style.FILL);
        p.setColor(ink);
        // Battery
        c.drawRoundRect(116, 6, 136, 26, 5, 5, p);
        c.drawRoundRect(137, 13, 139, 19, 1, 1, p);
        p.setColor(night ? 0xff192521 : 0xffe6f1eb);
        p.setTextSize(11.5f);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText("82", 126, 20, p);
        if (via == Rules.WIFI) {
            p.setColor(color(Rules.WIFI));
            area(75, 3, 113, 27);
            fan.rewind();
            fan.moveTo(94, 27);
            fan.arcTo(70, 3, 118, 51, 229, 82, false);
            fan.close();
            c.drawPath(fan, p);
            p.setShader(null);
            bars(c, 52, 4);
        } else {
            p.setTextAlign(Paint.Align.RIGHT);
            p.setTextSize(15);
            p.setColor(color(Rules.MOBILE));
            area(27, 5, 76, 26);
            c.drawText("5G", 47, 21, p);
            bars(c, 53, 4);
            area(84, 5, 107, 26);
            bars(c, 84, 3);
            p.setShader(null);
        }
        // The OS VPN key always retains its original tint.
        if (connected) {
            c.save();
            c.translate(via == Rules.WIFI ? 21 : 0, 0);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.8f);
            p.setColor(ink);
            c.drawCircle(5.5f, 16, 4, p);
            c.drawLine(9, 16, 20, 16, p);
            c.drawLine(18, 16, 18, 20, p);
            c.restore();
        }
    }

    private void bars(Canvas c, int x, int strength) {
        p.setColor(color(Rules.MOBILE));
        for (int i = 0; i < 4; i++) {
            if (i >= strength) p.setAlpha((color(Rules.MOBILE) >>> 24) / 4);
            c.drawRoundRect(x + i * 6, 20 - i * 5, x + i * 6 + 4.4f, 26, 1.7f, 1.7f, p);
        }
    }
}
