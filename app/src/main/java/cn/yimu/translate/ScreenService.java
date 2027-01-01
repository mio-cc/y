package cn.yimu.translate;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ScreenService extends AccessibilityService {
    static ScreenService connected;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private final Runnable scan = this::scan;
    private Options options;
    private TranslationSession translation;
    private WindowOcr ocr;
    private FloatingControls controls;
    private ScreenText.Frame frame;
    private List<ScreenText> pixels = Collections.emptyList();
    private List<ScreenText> lines = Collections.emptyList();
    private boolean paused, choosing, inspecting, recognizing, scheduled, dirty;
    private int revision, scroll, pageRevision;
    private long lastRead, lastShot, lastScroll, scheduledAt;
    private String warning = "";
    private Rect area;

    @Override protected void onServiceConnected() {
        options = new Options(this);
        connected = this;
    }

    boolean running() { return controls != null; }
    boolean paused() { return paused; }
    boolean cropped() { return area != null; }
    String status() {
        if (paused) return "已暂停";
        if (frame == null) return "等待可翻译的窗口";
        if (frame.password) return "密码页面 · 已暂停";
        if (!warning.isEmpty()) return warning;
        if (translation == null || lines.isEmpty()) return "等待文字";
        return translation.status();
    }

    void start() {
        if (running()) return;
        paused = false;
        area = null;
        try {
            controls = new FloatingControls(this, options);
            controls.attach();
            schedule(20);
        } catch (RuntimeException error) {
            stop();
            Toast.makeText(this, "浮窗创建失败，请重新开启译幕无障碍服务", Toast.LENGTH_LONG).show();
        }
    }

    private boolean active() { return running() && !paused && !choosing; }

    void stop() {
        reset();
        if (controls != null) controls.detach();
        controls = null;
        area = null;
        choosing = paused = false;
    }

    void pauseOrResume() {
        if (!running()) return;
        paused = !paused;
        reload();
    }

    void reload() {
        if (controls == null) return;
        reset();
        controls.collapse();
        schedule(25);
    }

    void chooseArea() {
        choosing = true;
        reset();
        controls.pick(rect -> {
            choosing = false;
            if (rect != null) area = rect;
            reload();
        });
    }

    void fullScreen() { area = null; reload(); }

    void switchMode() { options.set("mode", (options.mode() + 1) % 3); render(); }

    String currentApp() { return frame == null ? null : frame.app; }

    void exclude() {
        if (frame == null) return;
        Set<String> excluded = new HashSet<>(options.prefs.getStringSet("excluded", Collections.emptySet()));
        excluded.add(frame.app);
        options.prefs.edit().putStringSet("excluded", excluded).apply();
        Toast.makeText(this, "已排除此应用，可在设置中恢复", Toast.LENGTH_SHORT).show();
        reload();
    }

    void openApp() {
        controls.collapse();
        startActivity(new Intent(this, MainActivity.class).putExtra("settings", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    private void reset() {
        revision++;
        main.removeCallbacks(scan);
        scheduled = false;
        dirty = false;
        clearWindow();
    }

    private void clearWindow() {
        pageRevision++;
        frame = null;
        lines = pixels = Collections.emptyList();
        if (translation != null) translation.close();
        translation = null;
        if (Options.WINDOW_OCR && ocr != null) ocr.close();
        ocr = null;
        recognizing = false;
        lastShot = 0;
        warning = "";
        if (controls != null) controls.layer.clear();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!active()) return;
        int type = event.getEventType();
        if (event.getPackageName() != null && getPackageName().contentEquals(event.getPackageName())
                && type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && frame != null && frame.window != event.getWindowId()) {
            reset();
        } else if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED && frame != null && frame.window == event.getWindowId()) {
            scroll++;
            lastScroll = SystemClock.elapsedRealtime();
            pixels = Collections.emptyList();
            if (translation != null) {
                int dx = event.getScrollDeltaX(), dy = event.getScrollDeltaY();
                lines = frame.followScroll(lines, area, dx == -1 ? 0 : dx, dy == -1 ? 0 : dy);
                submitLines();
            }
        }
        dirty = true;
        long interval = switch (options.speed()) { case 0 -> 65; case 2 -> 240; default -> 105; };
        long next = Math.max(12, interval - (SystemClock.elapsedRealtime() - lastRead));
        schedule(next);
    }

    private void schedule(long delay) {
        if (!active() || inspecting) return;
        long due = SystemClock.uptimeMillis() + delay;
        if (scheduled && scheduledAt <= due) return;
        if (scheduled) main.removeCallbacks(scan);
        scheduled = true;
        scheduledAt = due;
        main.postAtTime(scan, due);
    }

    private boolean locked() {
        return !getSystemService(PowerManager.class).isInteractive() || getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private void scan() {
        scheduled = false;
        if (!active() || inspecting) return;
        if (locked()) {
            clearWindow();
            controls.updateStatus();
            schedule(700);
            return;
        }
        inspecting = true;
        dirty = false;
        lastRead = SystemClock.elapsedRealtime();
        int token = revision, motion = scroll;
        String source = options.from();
        Set<String> excluded = options.prefs.getStringSet("excluded", Collections.emptySet());
        reader.execute(() -> {
            ScreenText.Frame captured = null;
            try {
                AccessibilityNodeInfo root = getRootInActiveWindow();
                captured = ScreenText.read(root, source, getPackageName(), excluded);
            } catch (RuntimeException ignored) { /* Windows can disappear while traversing them. */ }
            ScreenText.Frame result = captured;
            main.post(() -> {
                inspecting = false;
                if (!active()) return;
                if (token != revision || motion != scroll) { schedule(25); return; }
                accept(locked() ? null : result);
                int idle = switch (options.speed()) { case 0 -> 245; case 2 -> 990; default -> 440; };
                schedule(dirty ? 45 : idle);
            });
        });
    }

    private void accept(ScreenText.Frame result) {
        if (result == null || result.password || result.bounds.isEmpty()) {
            clearWindow();
            frame = result;
            controls.updateStatus();
            return;
        }
        if (frame == null || frame.window != result.window || !result.app.equals(frame.app)
                || !result.bounds.equals(frame.bounds)) clearWindow();
        else if ((recognizing || !pixels.isEmpty()) && result.replaced(frame)) {
            pageRevision++;
            pixels = Collections.emptyList();
        }
        frame = result;
        if (translation == null) translation = new TranslationSession(this, options, this::render);
        showCurrent();
        if (Options.WINDOW_OCR && options.capture() != 1 && !result.incomplete && !recognizing) {
            long now = SystemClock.elapsedRealtime();
            int step = switch (options.speed()) { case 0 -> 340; case 2 -> 1450; default -> 650; };
            long remaining = Math.max(lastShot + step, lastScroll + 100) - now;
            if (remaining > 0) {
                schedule(remaining);
                return;
            }
            lastShot = now;
            recognizing = true;
            int motion = scroll, page = pageRevision;
            if (ocr == null) ocr = new WindowOcr(options.from());
            ocr.capture(this, result, (recognized, message) -> {
                recognizing = false;
                if (!active() || page != pageRevision || motion != scroll || frame == null || locked()) return;
                warning = message;
                pixels = recognized;
                showCurrent();
            });
            schedule(step);
        }
    }

    private void showCurrent() {
        lines = frame.combine(pixels, area, options.capture());
        submitLines();
    }

    private void submitLines() {
        List<String> texts = new ArrayList<>(lines.size());
        for (ScreenText line : lines) texts.add(line.source);
        translation.submit(texts);
        render();
    }

    private void render() {
        if (active() && translation != null) {
            controls.layer.display(lines, translation);
            controls.updateStatus();
        }
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (running()) {
            area = null;
            choosing = false;
            controls.reposition();
            reload();
        }
    }

    @Override public void onInterrupt() { stop(); }
    @Override public boolean onUnbind(Intent intent) {
        stop();
        if (connected == this) connected = null;
        return super.onUnbind(intent);
    }
    @Override public void onDestroy() {
        stop();
        reader.shutdownNow();
        if (connected == this) connected = null;
        super.onDestroy();
    }
}
