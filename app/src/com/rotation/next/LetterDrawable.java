package com.rotation.next;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Rounded square with a centered letter. */
final class LetterDrawable extends Drawable {
    private final String letter;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);

    LetterDrawable(String letter, int bgColor, int fgColor) {
        this.letter = letter;
        bg.setColor(bgColor);
        fg.setColor(fgColor);
        fg.setTextAlign(Paint.Align.CENTER);
        fg.setTypeface(Ui.MEDIUM);
    }

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        float r = b.width() * 0.28f;
        canvas.drawRoundRect(new RectF(b), r, r, bg);
        fg.setTextSize(b.height() * 0.48f);
        Paint.FontMetrics fm = fg.getFontMetrics();
        canvas.drawText(letter, b.exactCenterX(), b.exactCenterY() - (fm.ascent + fm.descent) / 2f, fg);
    }

    @Override public int getIntrinsicWidth() { return 96; }
    @Override public int getIntrinsicHeight() { return 96; }
    @Override public void setAlpha(int a) { bg.setAlpha(a); fg.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { fg.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
