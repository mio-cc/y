package cn.yimu.translate;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** The entire layer is non-touchable. Only the separate floating button handles gestures. */
final class TranslationLayer extends View {
    private record Label(RectF rect, StaticLayout layout) {}
    private record LayoutKey(String text, int boxWidth, int maxLines, int mode, int size, int color) {}
    // A scroll normally moves every label but changes only a few strings.
    private final LruCache<LayoutKey, StaticLayout> layouts = new LruCache<>(160);
    private final List<Label> labels = new ArrayList<>();
    private final Options options;
    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final int[] origin = new int[2];
    private String last = "";

    TranslationLayer(Context context, Options options) {
        super(context);
        this.options = options;
        density = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    void clear() {
        layouts.evictAll();
        if (last.isEmpty()) return;
        last = "";
        labels.clear();
        invalidate();
    }

    void display(List<ScreenText> lines, TranslationSession session) {
        if (getWidth() == 0 || lines.isEmpty()) { clear(); return; }
        StringBuilder fingerprint = new StringBuilder();
        int mode = options.mode();
        int color = options.color();
        int size = options.size();
        int opacity = options.opacity();
        fingerprint.append(mode).append(color).append(size).append(opacity).append('x').append(getWidth()).append(',').append(getHeight());
        List<ScreenText> translated = new ArrayList<>();
        for (ScreenText line : lines) {
            String value = session.result(line.source);
            if (value.isEmpty() || line.source.equalsIgnoreCase(value)) continue;
            translated.add(new ScreenText(line.box, value));
            fingerprint.append(line.box).append(value);
        }
        String current = fingerprint.toString();
        if (current.equals(last)) return;
        last = current;
        labels.clear();
        card.setColor(Options.SURFACES[color]);
        card.setAlpha(opacity * 255 / 100);
        getLocationOnScreen(origin);
        if (mode == 2 && !translated.isEmpty()) {
            StringBuilder text = new StringBuilder();
            for (int i = Math.max(0, translated.size() - 3); i < translated.size(); i++) {
                if (text.length() > 0) text.append('\n');
                text.append(translated.get(i).source);
            }
            int margin = Math.round(16 * density);
            Rect area = new Rect(margin, 0, getWidth() - margin, getHeight() - Math.round(72 * density));
            add(area, text.toString(), 2, size, color, lines);
        } else {
            for (ScreenText line : translated) {
                Rect bounds = new Rect(line.box);
                bounds.offset(-origin[0], -origin[1]);
                if (bounds.intersect(0, 0, getWidth(), getHeight())) add(bounds, line.source, mode, size, color, lines);
            }
        }
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        clear();
    }

    private StaticLayout layout(Rect box, String text, int mode, int size, int color, float padding) {
        float fontSize = size * getResources().getDisplayMetrics().scaledDensity;
        int maxLines = mode == 2 ? 4 : Math.max(2, Math.min(24, (int) (box.height() / fontSize) + 2));
        LayoutKey key = new LayoutKey(text, box.width(), maxLines, mode, size, color);
        StaticLayout cached = layouts.get(key);
        if (cached != null) return cached;
        TextPaint ink = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        ink.setColor(Options.INKS[color]);
        ink.setTextSize(fontSize);
        float maxWidth = Math.min(getWidth() - padding * 2, mode == 2 ? box.width() : Math.max(185 * density, box.width()));
        float desired = Math.min(maxWidth, Layout.getDesiredWidth(text, ink));
        float width = mode == 0 ? Math.max(desired, box.width() - 2 * padding) : desired;
        int textWidth = Math.max(1, (int) Math.ceil(width));
        StaticLayout layout = StaticLayout.Builder.obtain(text, 0, text.length(), ink, textWidth)
                .setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setEllipsize(TextUtils.TruncateAt.END).setMaxLines(maxLines).build();
        layouts.put(key, layout);
        return layout;
    }

    private boolean fits(RectF rect, List<ScreenText> sources) {
        if (rect.left < 0 || rect.top < 0 || rect.bottom > getHeight() || rect.right > getWidth()) return false;
        for (Label prior : labels) if (RectF.intersects(rect, prior.rect)) return false;
        for (ScreenText source : sources) {
            Rect box = source.box;
            if (rect.intersects(box.left - origin[0], box.top - origin[1], box.right - origin[0], box.bottom - origin[1])) return false;
        }
        return true;
    }

    private void placeBeside(RectF rect, Rect box, List<ScreenText> sources) {
        if (fits(rect, sources)) return;
        float left = rect.left, top = rect.top;
        float center = box.exactCenterY() - rect.height() / 2;
        rect.offsetTo(box.right + 4 * density, center);
        if (fits(rect, sources)) return;
        rect.offsetTo(box.left - rect.width() - 4 * density, center);
        if (fits(rect, sources)) return;
        rect.offsetTo(left, box.top - rect.height() - density);
        if (!fits(rect, sources)) rect.offsetTo(left, top);
    }

    private void add(Rect box, String text, int mode, int size, int color, List<ScreenText> sources) {
        float padding = (mode == 2 ? 10 : 3.5f) * density;
        StaticLayout layout = layout(box, text, mode, size, color, padding);
        int textWidth = layout.getWidth();
        float height = layout.getHeight() + padding * 1.3f;
        if (mode == 0) height = Math.max(height, box.height());
        float left = mode == 1 ? box.left : box.exactCenterX() - textWidth / 2f - padding;
        left = Math.max(0, Math.min(getWidth() - textWidth - 2 * padding, left));
        float top = switch (mode) {
            case 1 -> box.bottom + density;
            case 2 -> box.bottom - height;
            default -> box.exactCenterY() - height / 2;
        };
        top = Math.max(0, Math.min(getHeight() - height, top));
        RectF rect = new RectF(left, top, left + textWidth + padding * 2, top + height);
        if (mode == 1) placeBeside(rect, box, sources);
        for (Label prior : labels) {
            if (!RectF.intersects(rect, prior.rect)) continue;
            float shift = prior.rect.bottom + 1 - rect.top;
            if (shift > Math.min(height * .9f, 20 * density) || rect.bottom + shift > getHeight()) return;
            rect.offset(0, shift);
        }
        labels.add(new Label(rect, layout));
    }

    @Override protected void onDraw(Canvas canvas) {
        float radius = 5 * density;
        for (Label label : labels) {
            RectF box = label.rect;
            canvas.drawRoundRect(box, radius, radius, card);
            canvas.save();
            canvas.translate(box.centerX() - label.layout.getWidth() * .5f, box.centerY() - label.layout.getHeight() * .5f);
            label.layout.draw(canvas);
            canvas.restore();
        }
    }
}
