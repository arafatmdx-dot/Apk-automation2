package com.arafat.floattouch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

public class BubbleView extends View {
    public static final String[] STYLE_NAMES = {"ক্লাসিক (রিং)", "গোল", "রিং", "তিন লাইন"};
    public static final int[] COLORS = {
            0xFF2B2B2B, 0xFF000000, 0xFF1E88E5, 0xFFE53935, 0xFF43A047,
            0xFF8E24AA, 0xFFFB8C00, 0xFF00897B, 0xFFD81B60
    };
    public static final String[] COLOR_NAMES = {
            "ধূসর", "কালো", "নীল", "লাল", "সবুজ", "বেগুনি", "কমলা", "টিল", "গোলাপি"
    };

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int color = Prefs.DEF_COLOR;
    private int style = 0;

    public BubbleView(Context c) {
        super(c);
    }

    public void set(int color, int style) {
        this.color = color;
        this.style = style;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f;
        p.setStyle(Paint.Style.FILL);
        switch (style) {
            case 1:
                p.setColor(color);
                c.drawCircle(cx, cy, r, p);
                p.setColor(0xEEFFFFFF);
                c.drawCircle(cx, cy, r * 0.36f, p);
                break;
            case 2:
                p.setColor(color);
                c.drawCircle(cx, cy, r, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(r * 0.14f);
                p.setColor(0xEEFFFFFF);
                c.drawCircle(cx, cy, r * 0.5f, p);
                break;
            case 3: {
                p.setColor(color);
                rect.set(0, 0, w, h);
                c.drawRoundRect(rect, r * 0.5f, r * 0.5f, p);
                p.setColor(0xEEFFFFFF);
                float bw = r * 0.9f, bh = r * 0.13f;
                for (int i = -1; i <= 1; i++) {
                    float y = cy + i * r * 0.32f;
                    rect.set(cx - bw / 2, y - bh / 2, cx + bw / 2, y + bh / 2);
                    c.drawRoundRect(rect, bh / 2, bh / 2, p);
                }
                break;
            }
            default:
                p.setColor(color);
                rect.set(0, 0, w, h);
                c.drawRoundRect(rect, r * 0.5f, r * 0.5f, p);
                p.setColor(0x46FFFFFF);
                c.drawCircle(cx, cy, r * 0.70f, p);
                p.setColor(0x73FFFFFF);
                c.drawCircle(cx, cy, r * 0.52f, p);
                p.setColor(0xEEFFFFFF);
                c.drawCircle(cx, cy, r * 0.34f, p);
                break;
        }
    }
}
