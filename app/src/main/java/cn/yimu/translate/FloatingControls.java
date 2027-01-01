package cn.yimu.translate;

import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static android.view.WindowManager.LayoutParams.*;
import static cn.yimu.translate.Glyph.Symbol.*;

final class FloatingControls {
    private final ScreenService service;
    private final Options options;
    private final WindowManager windows;
    private final DisplayMetrics metrics;
    private final WindowManager.LayoutParams dock;
    private final LinearLayout bubble;
    final TranslationLayer layer;
    private RegionPicker picker;
    private TextView status;
    private int savedX, savedY;
    private float downX, downY;
    private int initialX, initialY;
    private boolean moved, peeking;
    private final Runnable peek = this::peekOriginal;

    FloatingControls(ScreenService service, Options options) {
        this.service = service;
        this.options = options;
        windows = service.getSystemService(WindowManager.class);
        metrics = service.getResources().getDisplayMetrics();
        layer = new TranslationLayer(service, options);
        bubble = new LinearLayout(service);
        bubble.setGravity(Gravity.CENTER);
        bubble.setOrientation(LinearLayout.VERTICAL);
        dock = params(WRAP_CONTENT, WRAP_CONTENT, FLAG_NOT_TOUCH_MODAL | FLAG_WATCH_OUTSIDE_TOUCH);
        dock.setTitle("译幕控制");
        savedX = options.prefs.getBoolean("right", true) ? metrics.widthPixels - dp(54) : dp(8);
        savedY = Math.round(metrics.heightPixels * options.prefs.getFloat("dockY", .42f));
    }

    private int dp(int value) { return Math.round(metrics.density * value); }

    private WindowManager.LayoutParams params(int width, int height, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(width, height, TYPE_ACCESSIBILITY_OVERLAY,
                FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | flags, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.layoutInDisplayCutoutMode = LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        return p;
    }

    void attach() {
        WindowManager.LayoutParams layout = params(MATCH_PARENT, MATCH_PARENT, FLAG_NOT_TOUCHABLE);
        layout.setTitle("译幕译文");
        windows.addView(layer, layout);
        collapse();
        windows.addView(bubble, dock);
    }

    private void background(int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF52C2825);
        bg.setStroke(dp(1), 0x45FFF9ED);
        bg.setCornerRadius(dp(radius));
        bubble.setBackground(bg);
    }

    void collapse() {
        finishPeek();
        status = null;
        bubble.removeAllViews();
        bubble.setContentDescription(service.paused() ? "译幕已暂停，轻触展开" : "译幕控制，轻触展开，按住查看原文");
        bubble.setPadding(0, 0, 0, 0);
        background(24);
        Glyph icon = new Glyph(service, service.paused() ? PLAY : BRAND, 0xFFFFF6E8, 21);
        bubble.addView(icon, dp(46), dp(46));
        bubble.setOnClickListener(v -> expand());
        bubble.setOnTouchListener(this::drag);
        dock.x = savedX;
        dock.y = savedY;
        if (bubble.isAttachedToWindow()) windows.updateViewLayout(bubble, dock);
    }

    private void peekOriginal() {
        peeking = true;
        bubble.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        layer.animate().cancel();
        layer.setAlpha(0);
    }

    private void finishPeek() {
        bubble.removeCallbacks(peek);
        if (!peeking) return;
        peeking = false;
        layer.animate().alpha(1).setDuration(115).start();
    }

    private boolean drag(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                initialX = dock.x;
                initialY = dock.y;
                downX = event.getRawX();
                downY = event.getRawY();
                moved = false;
                if (!service.paused()) bubble.postDelayed(peek, ViewConfiguration.getLongPressTimeout());
            }
            case MotionEvent.ACTION_MOVE -> {
                if (peeking) return true;
                int dx = Math.round(event.getRawX() - downX);
                int dy = Math.round(event.getRawY() - downY);
                if (!moved && Math.abs(dx) + Math.abs(dy) > dp(6)) {
                    moved = true;
                    bubble.removeCallbacks(peek);
                }
                if (moved) {
                    dock.x = Math.max(0, Math.min(metrics.widthPixels - dp(46), initialX + dx));
                    dock.y = Math.max(dp(30), Math.min(metrics.heightPixels - dp(92), initialY + dy));
                    windows.updateViewLayout(bubble, dock);
                }
            }
            case MotionEvent.ACTION_UP -> {
                boolean held = peeking;
                finishPeek();
                if (held) return true;
                if (!moved) { view.performClick(); return true; }
                boolean right = dock.x > (metrics.widthPixels - dp(46)) / 2;
                savedX = right ? metrics.widthPixels - dp(54) : dp(8);
                savedY = dock.y;
                options.prefs.edit().putBoolean("right", right).putFloat("dockY", savedY / (float) metrics.heightPixels).apply();
                collapse();
            }
            case MotionEvent.ACTION_CANCEL -> collapse();
        }
        return true;
    }

    private TextView text(String title, int size) {
        TextView view = new TextView(service);
        view.setText(title);
        view.setTextSize(size);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(0xFFFFF9F1);
        view.setIncludeFontPadding(false);
        return view;
    }

    private void action(LinearLayout row, Glyph.Symbol symbol, String label, Runnable run) {
        LinearLayout button = new LinearLayout(service);
        button.setGravity(Gravity.CENTER);
        button.setOrientation(LinearLayout.VERTICAL);
        button.addView(new Glyph(service, symbol, 0xFFFFF9F1, 19), dp(28), dp(28));
        button.addView(text(label, 12));
        button.setOnClickListener(v -> run.run());
        row.addView(button, dp(62), dp(55));
    }

    private void expand() {
        bubble.removeAllViews();
        bubble.setContentDescription(null);
        bubble.setOnClickListener(null);
        bubble.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) collapse();
            return false;
        });
        background(22);
        bubble.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout head = new LinearLayout(service);
        head.setGravity(Gravity.CENTER_VERTICAL);
        status = text("", 12);
        status.setTextColor(0xFFDDC9B4);
        status.setSingleLine();
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(status, dp(208), dp(34));
        Glyph close = new Glyph(service, CLOSE, 0xFFF7F2EB, 18);
        close.setContentDescription("收起控制面板");
        close.setOnClickListener(v -> collapse());
        head.addView(close, dp(40), dp(36));
        bubble.addView(head);
        updateStatus();
        LinearLayout first = new LinearLayout(service), second = new LinearLayout(service);
        action(first, service.paused() ? PLAY : PAUSE, service.paused() ? "继续" : "暂停", service::pauseOrResume);
        action(first, AREA, "框选", service::chooseArea);
        action(first, TRANSLATE, "全屏", service::fullScreen);
        action(first, STOP, "停止", service::stop);
        action(second, DISPLAY, Options.MODES[options.mode()].substring(0, 2), () -> { service.switchMode(); expand(); });
        action(second, BAN, "排除", () -> { if (service.currentApp() != null) service.exclude(); else collapse(); });
        action(second, SLIDERS, "设置", service::openApp);
        action(second, CLOSE, "收起", this::collapse);
        bubble.addView(first);
        bubble.addView(second);
        dock.x = savedX > metrics.widthPixels / 2 ? Math.max(0, metrics.widthPixels - dp(276)) : dp(8);
        dock.y = Math.max(dp(26), Math.min(metrics.heightPixels - dp(210), savedY));
        windows.updateViewLayout(bubble, dock);
        bubble.setAlpha(.4f);
        bubble.animate().alpha(1).setDuration(145).start();
    }

    void updateStatus() {
        if (status == null) return;
        String next = (service.cropped() ? "选区 · " : "") + service.status();
        if (!next.contentEquals(status.getText())) status.setText(next);
    }

    void pick(Consumer<Rect> result) {
        bubble.setVisibility(View.GONE);
        picker = new RegionPicker(service, rect -> {
            removePicker();
            result.accept(rect);
        });
        windows.addView(picker, params(MATCH_PARENT, MATCH_PARENT, 0));
    }

    private void removePicker() {
        if (picker != null && picker.isAttachedToWindow()) windows.removeViewImmediate(picker);
        picker = null;
        bubble.setVisibility(View.VISIBLE);
    }

    void reposition() {
        removePicker();
        savedX = options.prefs.getBoolean("right", true) ? metrics.widthPixels - dp(54) : dp(8);
        savedY = Math.round(metrics.heightPixels * options.prefs.getFloat("dockY", .42f));
    }

    void detach() {
        bubble.removeCallbacks(peek);
        removePicker();
        if (bubble.isAttachedToWindow()) windows.removeViewImmediate(bubble);
        if (layer.isAttachedToWindow()) windows.removeViewImmediate(layer);
    }
}
