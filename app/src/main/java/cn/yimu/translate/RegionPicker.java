package cn.yimu.translate;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.Consumer;

final class RegionPicker extends View {
    private final float dp;
    private final Consumer<Rect> selected;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF selection = new RectF();
    private float x, y;

    RegionPicker(Context context, Consumer<Rect> selected) {
        super(context);
        this.selected = selected;
        dp = getResources().getDisplayMetrics().density;
        setContentDescription("拖动选择翻译区域，轻触取消");
        setClickable(true);
    }

    @Override public boolean performClick() {
        super.performClick();
        selected.accept(null);
        return true;
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.clipOutRect(selection);
        canvas.drawColor(0x88312B25);
        canvas.restore();
        paint.setColor(0xFFFFFAF4);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * dp);
        canvas.drawRoundRect(selection, 6 * dp, 6 * dp, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF302D28);
        float center = getWidth() * .5f;
        canvas.drawRoundRect(center - 123 * dp, 54 * dp, center + 123 * dp, 96 * dp, 22 * dp, 22 * dp, paint);
        paint.setColor(0xFFFFFAF4);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(14 * dp);
        canvas.drawText("拖动框选翻译区域 · 轻触取消", center, 80 * dp, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> { x = event.getX(); y = event.getY(); }
            case MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                selection.set(x, y, event.getX(), event.getY());
                selection.sort();
                invalidate();
                if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    Rect rect = new Rect();
                    selection.roundOut(rect);
                    int[] offset = new int[2];
                    getLocationOnScreen(offset);
                    rect.offset(offset[0], offset[1]);
                    if (rect.width() >= 40 * dp && rect.height() >= 22 * dp) selected.accept(rect);
                    else performClick();
                }
            }
            case MotionEvent.ACTION_CANCEL -> selected.accept(null);
        }
        return true;
    }
}
