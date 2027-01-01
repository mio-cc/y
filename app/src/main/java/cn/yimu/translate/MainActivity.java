package cn.yimu.translate;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static cn.yimu.translate.Glyph.Symbol.*;

public final class MainActivity extends Activity {
    Options options;
    SettingsPanel settings;
    private Ui ui;
    private Wordbook book;
    final ExecutorService worker = Executors.newSingleThreadExecutor();
    Set<String> installed = Collections.emptySet();
    private LinearLayout root;
    private FrameLayout holder;
    private LinearLayout navigation;
    private Dialog sheet;
    private int page;
    private int pageScroll;
    private boolean returnedFromSettings;
    private boolean firstResume = true;
    private boolean selectingArea;
    private boolean lastRunning, lastPaused, lastConnected;
    private ScrollView scroll;
    private final Runnable observe = this::refreshStatus;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        options = new Options(this);
        if (getIntent().getBooleanExtra("settings", false)) page = 2;
        if (state != null) {
            page = state.getInt("page");
            selectingArea = state.getBoolean("select");
            returnedFromSettings = state.getBoolean("permission");
        }
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false);
        buildUi();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!intent.getBooleanExtra("settings", false)) return;
        if (sheet != null) sheet.dismiss();
        navigate(2);
    }

    void buildUi() {
        if (root != null) root.removeCallbacks(observe);
        if (book != null) book.close();
        ui = new Ui(this, options);
        book = new Wordbook(this, ui);
        settings = new SettingsPanel(this, ui);
        Window window = getWindow();
        window.setStatusBarColor(0);
        window.setNavigationBarColor(ui.surface);
        if (Build.VERSION.SDK_INT >= 29) window.setNavigationBarContrastEnforced(false);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (!ui.dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        window.getDecorView().setSystemUiVisibility(flags);
        root = ui.column();
        root.setBackgroundColor(ui.paper);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        holder = new FrameLayout(this);
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, ui.dp(600));
        root.addView(holder, new LinearLayout.LayoutParams(width, 0, 1));
        navigation = ui.row();
        navigation.setBackgroundColor(ui.surface);
        navigation.setGravity(Gravity.CENTER);
        ui.add(root, navigation, MATCH_PARENT, WRAP_CONTENT);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                int bars = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
                top = insets.getInsets(bars).top;
                bottom = insets.getInsets(bars | WindowInsets.Type.ime()).bottom;
            }
            view.setPadding(insets.getSystemWindowInsetLeft(), top, insets.getSystemWindowInsetRight(), 0);
            navigation.setPadding(0, ui.dp(5), 0, ui.dp(5) + bottom);
            return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : insets.consumeSystemWindowInsets();
        });
        setContentView(root);
        render(false);
        if (!firstResume) root.postDelayed(observe, 450);
    }

    void showSheet(Dialog dialog) {
        if (sheet != null && sheet.isShowing()) sheet.dismiss();
        sheet = dialog;
        dialog.show();
    }

    void navigate(int destination) {
        if (page == destination) { scroll.smoothScrollTo(0, 0); return; }
        if (page == 1) book.close();
        page = destination;
        pageScroll = 0;
        render(true);
    }

    private void navItem(int index, String title, Glyph.Symbol symbol) {
        boolean selected = page == index;
        int color = selected ? ui.ink : ui.soft;
        LinearLayout cell = ui.column();
        cell.setGravity(Gravity.CENTER);
        Glyph glyph = ui.icon(symbol, color, 22);
        if (selected) glyph.setBackground(ui.round(ui.haze, 18));
        ui.add(cell, glyph, 54, 31);
        ui.gap(cell, 3);
        ui.add(cell, ui.text(title, 11.5f, color, selected), WRAP_CONTENT, WRAP_CONTENT);
        ui.tap(cell, 0, 28, () -> navigate(index));
        cell.setSelected(selected);
        ui.add(navigation, cell, Math.min(192, (ui.screenWidth() - 12) / 3), 58);
    }

    void refresh() {
        pageScroll = scroll == null ? 0 : scroll.getScrollY();
        render(false);
    }

    void changed() {
        if (running()) ScreenService.connected.reload();
        refresh();
    }

    void render(boolean animate) {
        holder.removeAllViews();
        navigation.removeAllViews();
        navItem(0, "翻译", TRANSLATE);
        navItem(1, "词库", BOOK);
        navItem(2, "设置", SLIDERS);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout body = ui.column();
        int margin = ui.dp(ui.screenWidth() < 360 ? 16 : 21);
        body.setPadding(margin, 0, margin, ui.dp(18));
        scroll.addView(body);
        holder.addView(scroll, MATCH_PARENT, MATCH_PARENT);
        if (page == 0) home(body);
        else if (page == 1) book.show(body);
        else settings.show(body);
        if (animate) ui.enter(body);
        if (pageScroll > 0) {
            int y = pageScroll;
            ScrollView target = scroll;
            target.post(() -> target.scrollTo(0, y));
        }
        lastRunning = running();
        lastPaused = lastRunning && ScreenService.connected.paused();
        lastConnected = ScreenService.connected != null;
    }

    LinearLayout header(LinearLayout parent, String label) {
        LinearLayout header = ui.row();
        if (page == 0) {
            ui.add(header, ui.icon(BRAND, ui.ink, 28), 30, 34);
            ui.gap(header, 9);
        }
        TextView title = ui.text(label, page == 0 ? 24 : 26, ui.ink, true);
        title.setLetterSpacing(.025f);
        ui.flex(header, title, WRAP_CONTENT);
        ui.add(parent, header, MATCH_PARENT, ui.screenHeight() < 710 ? 64 : 76);
        return header;
    }

    static boolean running() { return ScreenService.connected != null && ScreenService.connected.running(); }

    private void home(LinearLayout body) {
        LinearLayout header = header(body, "译幕");
        boolean active = running();
        boolean paused = active && ScreenService.connected.paused();
        LinearLayout state = ui.row();
        View dot = new View(this);
        dot.setBackground(ui.round(active && !paused ? ui.accent : ui.soft, 6));
        ui.add(state, dot, 6, 6);
        ui.gap(state, 7);
        String label = active ? (paused ? "已暂停" : "翻译中") : "未开启";
        state.addView(ui.text(label, 13, ui.sub, false));
        ui.pad(state, 11, 0);
        ui.tap(state, ui.rule, 18, this::instructions);
        ui.add(header, state, WRAP_CONTENT, 32);
        boolean small = ui.screenHeight() < 740;
        int height = Math.min(small ? 170 : 227, Math.max(153, (int) ((ui.screenWidth() - 42) * .58f)));
        ui.add(body, preview(), MATCH_PARENT, height);
        ui.gap(body, small ? 14 : 20);
        ui.add(body, languages(), MATCH_PARENT, 68);
        ui.gap(body, small ? 12 : 16);
        LinearLayout group = ui.card();
        ui.item(group, ENGINE, "翻译引擎", options.engine(), settings::engine);
        ui.item(group, DISPLAY, "显示方式", Options.MODES[options.mode()], settings::display);
        ui.item(group, AREA, "翻译区域", (active && ScreenService.connected.cropped()) || selectingArea ? "自选区域" : "全屏", this::area);
        body.addView(group);
        ui.gap(body, small ? 18 : 24);
        if (!active) {
            ui.add(body, ui.action(selectingArea ? "开始框选翻译" : "开始全屏翻译", TRANSLATE, true, this::begin), MATCH_PARENT, 58);
        } else {
            LinearLayout buttons = ui.row();
            ui.flex(buttons, ui.action(paused ? "继续翻译" : "暂停翻译", paused ? PLAY : PAUSE, true, () -> {
                if (running()) ScreenService.connected.pauseOrResume();
                refresh();
            }), 56);
            ui.gap(buttons, 12);
            ui.flex(buttons, ui.action("停止", STOP, false, () -> {
                if (running()) ScreenService.connected.stop();
                refresh();
            }), 56);
            body.addView(buttons);
        }
        LinearLayout foot = ui.row();
        foot.setGravity(Gravity.CENTER);
        ui.add(foot, ui.icon(options.cloud() ? SPARK : SHIELD, ui.sub, 14), 20, 20);
        ui.gap(foot, 3);
        String message = options.cloud() ? "待译文字将发送至所选模型" : "本机处理 · 屏幕内容留在设备上";
        if (active) message = "轻触浮窗控制翻译 · 长按查看原文";
        else if (!options.cloud() && !hasModels() && !options.dictionaryPair()) message = "此语言对可用个人术语或离线句译包";
        foot.addView(ui.text(message, 12.5f, ui.sub, false));
        ui.tap(foot, 0, 12, this::instructions);
        ui.add(body, foot, MATCH_PARENT, 45);
    }

    LinearLayout languages() {
        LinearLayout pair = ui.row();
        pair.setBackground(ui.round(ui.surface, 21));
        ui.flex(pair, language(true), MATCH_PARENT);
        Glyph swap = ui.icon(SWAP, ui.ink, 20);
        swap.setContentDescription("交换源语言与目标语言");
        ui.tap(swap, ui.paper, 22, () -> {
            swap.animate().rotation(180).setDuration(200).setInterpolator(Ui.EASE).withEndAction(() -> {
                if (!swap.isAttachedToWindow()) return;
                options.setPair(options.target(), options.source());
                changed();
            }).start();
        });
        ui.add(pair, swap, 42, 42);
        ui.flex(pair, language(false), MATCH_PARENT);
        return pair;
    }

    private LinearLayout language(boolean source) {
        int index = source ? options.source() : options.target();
        LinearLayout side = ui.row();
        side.setGravity(Gravity.CENTER);
        side.addView(ui.text(Options.LANGUAGES[index], ui.screenWidth() < 370 ? 15 : 17, ui.ink, true));
        ui.gap(side, 6);
        ui.add(side, ui.icon(DOWN, ui.sub, 13), 14, 22);
        ui.tap(side, 0, 21, () -> ui.choose(source ? "原文语言" : "译文语言", Options.LANGUAGES, index, null, chosen -> {
            int a = source ? chosen : options.source();
            int b = source ? options.target() : chosen;
            if (a == b) options.setPair(options.target(), options.source());
            else options.setPair(a, b);
            changed();
        }));
        return side;
    }

    FrameLayout preview() {
        FrameLayout hero = new FrameLayout(this);
        hero.setBackground(ui.round(0xFFE6D9C9, 25));
        hero.setClipToOutline(true);
        hero.addView(new DuneView(this), MATCH_PARENT, MATCH_PARENT);
        LinearLayout tag = ui.row();
        ui.add(tag, ui.icon(AREA, 0xFF655445, 15), 17, 21);
        ui.gap(tag, 5);
        TextView preview = ui.text("效果预览", 12, 0xFF655445, false);
        tag.addView(preview);
        ui.place(hero, tag, WRAP_CONTENT, 32, Gravity.LEFT | Gravity.TOP, 19, 10);
        String[] lines = {"Beyond the dunes", "沙丘之外", "砂丘の向こう", "모래 언덕 너머", "Au-delà des dunes", "Hinter den Dünen", "Tras las dunas", "Oltre le dune", "Além das dunas"};
        TextView source = ui.text(lines[options.source()], 23.5f, 0xFF322820, false);
        source.setTypeface(Typeface.SERIF);
        source.setMaxLines(2);
        source.setAutoSizeTextTypeUniformWithConfiguration(14, 24, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        ui.place(hero, source, Math.min(246, (int) ((ui.screenWidth() - 42) * .65f)), 40, Gravity.LEFT | Gravity.CENTER_VERTICAL, 19, -16);
        int color = options.color();
        TextView translation = ui.text(lines[options.target()], options.size(), Options.INKS[color], false);
        translation.setMaxWidth(ui.dp(Math.min(294, ui.screenWidth() - 91)));
        translation.setMaxLines(2);
        translation.setGravity(Gravity.CENTER);
        translation.setBackground(ui.round((Options.SURFACES[color] & 0xFFFFFF) | (options.opacity() * 255 / 100 << 24), 8));
        ui.pad(translation, 10, 5);
        int mode = options.mode();
        if (mode == 2) ui.place(hero, translation, WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM, 0, 15);
        else ui.place(hero, translation, WRAP_CONTENT, WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 20, mode == 0 ? -13 : 20);
        if (mode == 0) source.setAlpha(0);
        FrameLayout toggle = new FrameLayout(this);
        toggle.setBackground(ui.round(0x66FFFCF5, 20));
        Glyph on = ui.icon(EYE, 0xFF514237, 18);
        Glyph off = ui.icon(EYE_OFF, 0xFF514237, 18);
        off.setAlpha(0);
        toggle.addView(on, MATCH_PARENT, MATCH_PARENT);
        toggle.addView(off, MATCH_PARENT, MATCH_PARENT);
        ui.place(hero, toggle, 34, 34, Gravity.RIGHT | Gravity.TOP, 13, 11);
        hero.setContentDescription("翻译预览，轻触查看原文");
        hero.setOnClickListener(view -> {
            boolean hidden = !view.isSelected();
            view.setSelected(hidden);
            translation.animate().alpha(hidden ? 0 : 1).translationY(hidden ? ui.dp(4) : 0).setDuration(180).start();
            if (mode == 0) source.animate().alpha(hidden ? 1 : 0).setDuration(180).start();
            on.animate().alpha(hidden ? 0 : 1).setDuration(150).start();
            off.animate().alpha(hidden ? 1 : 0).setDuration(150).start();
            preview.setText(hidden ? "原文预览" : "效果预览");
            hero.setContentDescription(hidden ? "原文预览，轻触显示译文" : "翻译预览，轻触查看原文");
        });
        return hero;
    }

    private void area() {
        ui.choose("翻译区域", new String[]{"全屏", "自选区域"}, (running() && ScreenService.connected.cropped()) || selectingArea ? 1 : 0,
                new String[]{"跟随整个前台应用的内容", "开始翻译后，返回上一个应用并拖动框选"}, index -> {
                    selectingArea = index == 1;
                    if (!selectingArea && running()) ScreenService.connected.fullScreen();
                    if (selectingArea && running()) startPicker();
                    refresh();
                });
    }

    private void startPicker() {
        selectingArea = false;
        moveTaskToBack(true);
        root.postDelayed(() -> { if (running()) ScreenService.connected.chooseArea(); }, 380);
    }

    private void begin() {
        if (!options.cloud() && !options.dictionaryPair() && !hasModels() && options.terms().getAll().isEmpty()) {
            settings.packs();
            return;
        }
        if (ScreenService.connected == null) { permissions(); return; }
        ScreenService.connected.start();
        refresh();
        if (running()) {
            if (selectingArea) startPicker();
            else {
                ui.toast("翻译已开启，轻触浮窗可暂停或停止");
                moveTaskToBack(true);
            }
        }
    }

    boolean hasModels() { return installed.contains(options.from()) && installed.contains(options.to()); }
    void loadModels(Runnable then) {
        Models.installed().addOnCompleteListener(this, task -> {
            if (task.isSuccessful()) installed = task.getResult();
            if (then != null) then.run();
        });
    }

    void permissions() {
        Ui.Sheet info = ui.new Sheet("开启屏幕翻译");
        info.noteLine("请在系统的「已安装的应用」或「已下载的应用」中找到「译幕 · 屏幕翻译」，启用服务后返回这里。部分手机需在应用信息菜单中允许受限制的设置。");
        info.noteLine("点击开始后，译幕通过无障碍服务读取当前窗口的可见文字和位置，并显示可穿透的译文。Android 14 及以上可在本机识别窗口画面。可用浮窗暂停、停止或排除应用。");
        info.noteLine(options.cloud() ? "你已选择大模型。可见的待译文本和匹配的术语会发送到配置的 HTTPS 服务。" : "当前使用本地离线翻译。屏幕文字和图像在设备上处理。");
        info.button("同意并前往系统设置", () -> {
            info.dismiss();
            returnedFromSettings = true;
            try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
            catch (Exception e) { ui.toast("请从系统设置进入无障碍服务"); }
        });
        info.show();
    }

    void instructions() {
        Ui.Sheet sheet = ui.new Sheet("使用说明");
        sheet.noteLine("选好语言和引擎后，轻触「开始全屏翻译」。切到阅读器、浏览器或游戏，译文会随当前窗口更新。轻触首页沙丘可对比原文。");
        sheet.noteLine("拖动浮窗可贴边，按住查看原文，松开恢复译文。轻触浮窗可暂停、框选、切换显示方式、排除当前应用或停止。横竖屏切换会恢复全屏。");
        sheet.noteLine("离线英汉词库直接提供单词与常用词组释义。长句建议先下载离线句译包，或配置大模型。模型联网时会发送待译文字及命中术语，图片始终在本机识别。");
        sheet.noteLine(Options.WINDOW_OCR ? "智能识别会合并界面文字和窗口 OCR。受保护的画面可能无法取图。" : "当前系统使用界面文字跟随。图片与视频字幕的窗口 OCR 需要 Android 14 或更高版本。");
        sheet.button("知道了", sheet::dismiss);
        sheet.show();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("page", page);
        out.putBoolean("select", selectingArea);
        out.putBoolean("permission", returnedFromSettings);
    }

    @Override protected void onResume() {
        super.onResume();
        Set<String> previous = installed;
        loadModels(() -> { if (!previous.equals(installed)) refresh(); });
        if (!firstResume && page != 1) refresh();
        firstResume = false;
        root.postDelayed(observe, 450);
    }

    private void refreshStatus() {
        boolean connected = ScreenService.connected != null;
        boolean paused = running() && ScreenService.connected.paused();
        if (lastRunning != running() || lastPaused != paused || lastConnected != connected) {
            if (page != 1) refresh();
        }
        if (returnedFromSettings && connected) {
            returnedFromSettings = false;
            ui.toast("服务已就绪，点击开始全屏翻译");
        }
        root.postDelayed(observe, 550);
    }

    @Override protected void onPause() { root.removeCallbacks(observe); super.onPause(); }
    @Override protected void onDestroy() {
        if (sheet != null) sheet.dismiss();
        book.close();
        worker.shutdownNow();
        super.onDestroy();
    }
}
