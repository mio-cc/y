package cn.yimu.translate;

import android.animation.ObjectAnimator;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.function.IntConsumer;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static cn.yimu.translate.Glyph.Symbol.*;

class Ui {
    final MainActivity activity;
    final Options options;
    final boolean dark;
    final int paper, surface, ink, sub, soft, rule, accent, haze, button, buttonText;
    private final float density;
    static final PathInterpolator EASE = new PathInterpolator(.2f, .8f, .2f, 1);

    Ui(MainActivity activity, Options options) {
        this.activity = activity;
        this.options = options;
        density = activity.getResources().getDisplayMetrics().density;
        int system = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        dark = options.theme() == 2 || (options.theme() == 0 && system == Configuration.UI_MODE_NIGHT_YES);
        paper = dark ? 0xFF191816 : 0xFFF7F5F1;
        surface = dark ? 0xFF272522 : 0xFFFFFFFF;
        ink = dark ? 0xFFF4EEE6 : 0xFF282522;
        sub = dark ? 0xFFC3B9AE : 0xFF6F6860;
        soft = dark ? 0xFFB0A69D : 0xFF867F77;
        rule = dark ? 0xFF3B3834 : 0xFFEDE9E4;
        accent = dark ? 0xFFDEC3AB : 0xFF84644D;
        haze = dark ? 0xFF3E352E : 0xFFEFE7DE;
        button = dark ? 0xFFECDCCA : 0xFF2B2825;
        buttonText = dark ? 0xFF29241E : 0xFFFFFCF8;
    }

    int dp(float size) { return Math.round(density * size); }
    int measure(int size) { return size < 0 ? size : dp(size); }
    int screenWidth() { return Math.round(activity.getResources().getDisplayMetrics().widthPixels / density); }
    int screenHeight() { return activity.getResources().getConfiguration().screenHeightDp; }
    void toast(String text) { Toast.makeText(activity, text, Toast.LENGTH_SHORT).show(); }

    GradientDrawable round(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    void tap(View view, int color, int radius, Runnable action) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x23F4E8D9 : 0x20736150),
                round(color, radius), round(Color.WHITE, radius)));
        view.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });
    }

    void pad(View view, int x, int y) { view.setPadding(dp(x), dp(y), dp(x), dp(y)); }
    LinearLayout column() {
        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }
    LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        return row;
    }
    LinearLayout card() {
        LinearLayout list = column();
        list.setBackground(round(surface, 22));
        list.setClipToOutline(true);
        return list;
    }
    void add(LinearLayout parent, View view, int width, int height) {
        parent.addView(view, new LinearLayout.LayoutParams(measure(width), measure(height)));
    }
    void flex(LinearLayout parent, View view, int height) {
        parent.addView(view, new LinearLayout.LayoutParams(0, measure(height), 1));
    }
    void place(FrameLayout parent, View view, int width, int height, int gravity, int x, int y) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(measure(width), measure(height), gravity);
        if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.RIGHT) lp.rightMargin = dp(x);
        else lp.leftMargin = dp(x);
        if ((gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) lp.bottomMargin = dp(y);
        else lp.topMargin = dp(y);
        parent.addView(view, lp);
    }
    void gap(LinearLayout parent, int size) {
        boolean vertical = parent.getOrientation() == LinearLayout.VERTICAL;
        add(parent, new View(activity), vertical ? 1 : size, vertical ? size : 1);
    }
    void divider(LinearLayout list, int margin) {
        View line = new View(activity);
        line.setBackgroundColor(rule);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT, 1);
        lp.leftMargin = dp(margin);
        lp.rightMargin = dp(18);
        list.addView(line, lp);
    }
    TextView text(String title, float size, int color, boolean bold) {
        TextView label = new TextView(activity);
        label.setText(title);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        label.setTextColor(color);
        label.setIncludeFontPadding(false);
        label.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL), Typeface.BOLD);
        return label;
    }
    TextView note(String title) {
        TextView view = text(title, 13, sub, false);
        view.setLineSpacing(dp(4), 1);
        return view;
    }
    void heading(LinearLayout parent, String title) {
        gap(parent, 20);
        TextView heading = text(title, 13, sub, true);
        pad(heading, 4, 0);
        add(parent, heading, MATCH_PARENT, 23);
        gap(parent, 8);
    }
    Glyph icon(Glyph.Symbol symbol, int color, int size) { return new Glyph(activity, symbol, color, size); }
    Glyph iconButton(Glyph.Symbol symbol, int color, String name, Runnable action) {
        Glyph view = icon(symbol, color, 20);
        tap(view, 0, 24, action);
        view.setContentDescription(name);
        return view;
    }
    LinearLayout action(String title, Glyph.Symbol symbol, boolean primary, Runnable callback) {
        LinearLayout root = row();
        root.setGravity(Gravity.CENTER);
        int color = primary ? buttonText : accent;
        if (symbol != null) {
            add(root, icon(symbol, color, 21), 23, 24);
            gap(root, 9);
        }
        root.addView(text(title, 16, color, true));
        root.setMinimumHeight(dp(51));
        tap(root, primary ? button : haze, 18, callback);
        return root;
    }
    void item(LinearLayout parent, Glyph.Symbol icon, String label, String value, Runnable run) {
        if (parent.getChildCount() > 0) divider(parent, icon == null ? 18 : 55);
        LinearLayout item = row();
        pad(item, 17, 0);
        item.setMinimumHeight(dp(60));
        if (icon != null) {
            add(item, icon(icon, ink, 20), 23, 34);
            gap(item, 13);
        }
        TextView name = text(label, 15.5f, ink, false);
        flex(item, name, WRAP_CONTENT);
        if (value != null && !value.isEmpty()) {
            TextView subtitle = text(value, 14, sub, false);
            subtitle.setMaxWidth(dp(Math.max(76, screenWidth() / 3)));
            subtitle.setSingleLine();
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            item.addView(subtitle);
            gap(item, 7);
        }
        if (run != null) {
            add(item, icon(RIGHT, soft, 14), 16, 24);
            tap(item, 0, 0, run);
        }
        add(parent, item, MATCH_PARENT, WRAP_CONTENT);
    }

    EditText field(String hint, String value, boolean multiline) {
        EditText input = new EditText(activity);
        input.setTextSize(15);
        input.setHint(hint);
        input.setTextColor(ink);
        input.setHintTextColor(soft);
        input.setSingleLine(!multiline);
        if (multiline) {
            input.setMinLines(2);
            input.setMaxLines(6);
            input.setGravity(Gravity.TOP);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        }
        input.setText(value);
        input.setBackground(round(dark ? paper : 0xFFF5F2EE, 14));
        input.setMinimumHeight(dp(52));
        input.setSaveEnabled(false);
        pad(input, 14, 13);
        return input;
    }

    void enter(View view) {
        view.setAlpha(.2f);
        view.setTranslationY(dp(10));
        view.animate().translationY(0).alpha(1).setDuration(240).setInterpolator(EASE).start();
    }

    final class Sheet {
        final Dialog dialog;
        final LinearLayout body = column();
        final LinearLayout container = column();
        final ScrollView scroll = new ScrollView(activity);

        Sheet(String name) {
            dialog = new Dialog(activity, R.style.AppTheme);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            Window w = dialog.getWindow();
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(.32f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setNavigationBarColor(surface);
            w.setStatusBarColor(0);
            w.getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            dialog.setCanceledOnTouchOutside(true);
            GradientDrawable bg = round(surface, 0);
            float r = dp(28);
            bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
            container.setBackground(bg);
            container.setPadding(dp(22), dp(12), dp(22), dp(18));
            LinearLayout header = row();
            flex(header, text(name, 21, ink, true), WRAP_CONTENT);
            add(header, iconButton(CLOSE, sub, "关闭", this::dismiss), 44, 44);
            add(container, header, MATCH_PARENT, 54);
            scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(body);
            add(container, scroll, MATCH_PARENT, WRAP_CONTENT);
            dialog.setContentView(container);
        }

        void noteLine(String message) { body.addView(note(message)); gap(body, 13); }
        void button(String label, Runnable run) { add(body, action(label, null, true, run), MATCH_PARENT, 52); }
        void dismiss() { dialog.dismiss(); }
        void show() {
            activity.showSheet(dialog);
            Window window = dialog.getWindow();
            int width = Math.min(activity.getResources().getDisplayMetrics().widthPixels, dp(560));
            window.setLayout(width, WRAP_CONTENT);
            container.setOnApplyWindowInsetsListener((v, insets) -> {
                int bottom = 0;
                if (android.os.Build.VERSION.SDK_INT >= 35) {
                    bottom = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime()).bottom;
                }
                container.setPadding(dp(22), dp(12), dp(22), dp(18) + bottom);
                return insets;
            });
            container.requestApplyInsets();
            ObjectAnimator animation = ObjectAnimator.ofFloat(container, View.TRANSLATION_Y, dp(38), 0);
            animation.setDuration(245);
            animation.setInterpolator(EASE);
            animation.start();
        }
    }

    void choose(String name, String[] values, int selected, String[] details, IntConsumer callback) {
        Sheet sheet = new Sheet(name);
        for (int i = 0; i < values.length; i++) {
            int index = i;
            LinearLayout line = row();
            pad(line, 14, 12);
            line.setMinimumHeight(dp(54));
            LinearLayout copy = column();
            copy.addView(text(values[i], 16, ink, selected == i));
            if (details != null) { gap(copy, 4); copy.addView(note(details[i])); }
            flex(line, copy, WRAP_CONTENT);
            if (selected == i) add(line, icon(CHECK, accent, 19), 25, 28);
            tap(line, selected == i ? haze : 0, 14, () -> { sheet.dismiss(); callback.accept(index); });
            sheet.body.addView(line);
            gap(sheet.body, 3);
        }
        sheet.show();
    }
}
