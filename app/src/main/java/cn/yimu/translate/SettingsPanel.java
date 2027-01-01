package cn.yimu.translate;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static cn.yimu.translate.Glyph.Symbol.*;

final class SettingsPanel {
    private final MainActivity host;
    private final Options options;
    private final Ui ui;

    SettingsPanel(MainActivity host, Ui ui) {
        this.host = host;
        this.ui = ui;
        options = host.options;
    }

    void show(LinearLayout body) {
        LinearLayout header = host.header(body, "设置");
        ui.add(header, ui.iconButton(INFO, ui.sub, "使用说明", host::instructions), 44, 44);
        LinearLayout translation = ui.card();
        ui.item(translation, SHIELD, "无障碍服务", ScreenService.connected == null ? "未启用" : "已就绪", host::permissions);
        ui.item(translation, ENGINE, "翻译引擎", options.engine(), this::engine);
        ui.item(translation, SPARK, "大模型接口", options.model(), this::cloud);
        ui.item(translation, AREA, "识别来源", Options.CAPTURE[options.capture()], this::capture);
        ui.item(translation, SPEED, "跟随速度", Options.SPEEDS[options.speed()], this::speed);
        body.addView(translation);
        ui.heading(body, "阅读体验");
        LinearLayout appearance = ui.card();
        ui.item(appearance, DISPLAY, "显示方式", Options.MODES[options.mode()], this::display);
        ui.item(appearance, TEXT, "译文样式", Options.COLORS[options.color()] + " · " + options.size() + " sp", this::typography);
        ui.item(appearance, SUN, "应用外观", Options.THEMES[options.theme()], () ->
                ui.choose("应用外观", Options.THEMES, options.theme(), null, index -> {
                    options.set("theme", index);
                    host.buildUi();
                }));
        body.addView(appearance);
        ui.heading(body, "隐私与关于");
        LinearLayout about = ui.card();
        ui.item(about, BAN, "排除应用", exclusions().size() + " 个", this::excluded);
        ui.item(about, SHIELD, "数据与隐私", null, this::privacy);
        ui.item(about, GUIDE, "研究依据", "论文原文", this::research);
        ui.item(about, BOOK, "资源与许可", "译幕 1.0.0", this::license);
        body.addView(about);
    }

    void display() {
        ui.choose("显示方式", Options.MODES, options.mode(), new String[]{
                "在文字所在位置显示译文，适合阅读长文", "在原文下方或右侧附上译文，适合对照阅读", "在屏幕下方集中显示最后几行，适合对白与字幕"
        }, index -> apply("mode", index));
    }

    private void speed() {
        ui.choose("跟随速度", Options.SPEEDS, options.speed(), new String[]{
                "优先响应连续变化，耗电较高", "适合网页、小说与日常应用", "降低轮询和画面识别频率"
        }, index -> apply("speed", index));
    }

    private void capture() {
        if (!Options.WINDOW_OCR) {
            Ui.Sheet info = ui.new Sheet("界面文字");
            info.noteLine("此设备可以跟随界面文字和滚动事件。Android 14 起支持单独截取应用窗口，可进一步识别图片、游戏和视频字幕。");
            info.button("知道了", info::dismiss);
            info.show();
            return;
        }
        ui.choose("识别来源", Options.CAPTURE, options.capture(), new String[]{
                "优先读取界面文字，用本机 OCR 补充图像中的文字", "仅读取可访问的文字节点，适合文本为主的应用", "在本机识别当前应用窗口，适合游戏和视频"
        }, index -> apply("capture", index));
    }

    private void apply(String key, int value) {
        options.set(key, value);
        host.changed();
    }

    void engine() {
        ui.choose("翻译引擎", new String[]{"本地离线", "大模型 · LLM"}, options.cloud() ? 1 : 0, new String[]{
                "内置英汉词库与个人术语。整句翻译需下载对应语言包。",
                "使用兼容 OpenAI 的接口。在同一批次内结合上下文，英译中时先显示词库释义。"
        }, index -> {
            if (index == 1) { cloud(); return; }
            options.prefs.edit().putBoolean("cloud", false).apply();
            host.changed();
            if (!options.dictionaryPair() && !host.hasModels()) packs();
        });
    }

    private void cloud() {
        Ui.Sheet sheet = ui.new Sheet("大模型接口");
        sheet.dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        sheet.noteLine("兼容 Chat Completions。启用后，待译文字和匹配的术语发送至下方服务，费用由服务商收取。");
        EditText address = ui.field("https://…/v1", options.url(), false);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText model = ui.field("模型标识", options.model(), false);
        boolean stored = !options.encryptedKey().isEmpty();
        EditText key = ui.field(stored ? "已加密保存，留空沿用" : "服务商需要时填写", "", false);
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setTypeface(Typeface.DEFAULT);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        inputRow(sheet, "服务地址", address);
        inputRow(sheet, "模型名称", model);
        inputRow(sheet, "API 密钥", key);
        TextView status = ui.note("测试将发送示例单词 Hello。更换地址需重新输入密钥。");
        sheet.body.addView(status);
        ui.gap(sheet.body, 15);
        LinearLayout buttons = ui.row();
        CloudClient client = new CloudClient();
        sheet.dialog.setOnDismissListener(ignored -> client.close());
        Runnable test = () -> submit(sheet, address, model, key, status, client, true, buttons);
        Runnable save = () -> submit(sheet, address, model, key, status, client, false, buttons);
        ui.flex(buttons, ui.action("测试连接", null, false, test), 52);
        ui.gap(buttons, 10);
        ui.flex(buttons, ui.action("保存并启用", null, true, save), 52);
        sheet.body.addView(buttons);
        if (stored) {
            ui.gap(sheet.body, 8);
            ui.item(sheet.body, null, "清除密钥并切回离线", null, () -> {
                options.prefs.edit().remove("secret").putBoolean("cloud", false).apply();
                sheet.dismiss();
                host.changed();
                ui.toast("密钥已清除");
            });
        }
        sheet.show();
    }

    private void inputRow(Ui.Sheet sheet, String name, EditText field) {
        sheet.body.addView(ui.text(name, 13, ui.sub, true));
        ui.gap(sheet.body, 7);
        sheet.body.addView(field);
        ui.gap(sheet.body, 13);
    }

    private void submit(Ui.Sheet sheet, EditText address, EditText model, EditText key, TextView status,
                        CloudClient client, boolean testing, LinearLayout buttons) {
        String url = address.getText().toString().trim();
        String name = model.getText().toString().trim();
        String token = key.getText().toString().trim();
        String old = options.encryptedKey();
        try { CloudClient.endpoint(url); }
        catch (Exception e) { status.setText("请填写有效的 HTTPS 地址，去掉查询参数"); return; }
        if (name.isEmpty()) { status.setText("请填写模型名称"); return; }
        if (!old.isEmpty() && token.isEmpty() && !url.equals(options.url())) {
            status.setText("服务地址已变更，请输入新密钥或先清除旧密钥");
            return;
        }
        buttons.setVisibility(View.GONE);
        address.setEnabled(false);
        model.setEnabled(false);
        key.setEnabled(false);
        status.setText(testing ? "正在翻译测试词…" : "保存中…");
        host.worker.execute(() -> {
            String message;
            SharedPreferences.Editor config = null;
            try {
                if (testing) {
                    String activeKey = token.isEmpty() ? KeyVault.decrypt(old, url) : token;
                    String sample = client.translate(url, name, activeKey, "en", "zh",
                            Collections.singletonList("Hello"), Collections.emptyMap()).get("Hello");
                    message = "连接成功 · Hello → " + sample;
                } else {
                    String encrypted = token.isEmpty() ? old : KeyVault.encrypt(token, url);
                    config = options.prefs.edit().putString("url", url).putString("model", name)
                            .putString("secret", encrypted).putBoolean("cloud", true);
                    message = "已切换至大模型";
                }
            } catch (Exception e) {
                message = CloudClient.error(e);
            }
            String result = message;
            SharedPreferences.Editor pending = config;
            host.runOnUiThread(() -> {
                if (!sheet.dialog.isShowing()) return;
                if (pending != null) {
                    pending.apply();
                    sheet.dismiss();
                    host.changed();
                    ui.toast(result);
                    return;
                }
                address.setEnabled(true);
                model.setEnabled(true);
                key.setEnabled(true);
                status.setText(result);
                buttons.setVisibility(View.VISIBLE);
            });
        });
    }

    void packs() {
        Ui.Sheet sheet = ui.new Sheet("离线句译包");
        String from = options.from(), to = options.to();
        sheet.noteLine(options.pair() + "\n按需下载 Google ML Kit 语言包，每种约 30 MB。英语为内置中转语言。下载后可在本机离线翻译整句。");
        LinearLayout list = ui.column();
        sheet.body.addView(list);
        TextView status = ui.note("正在检查本机资源…");
        sheet.body.addView(status);
        ui.gap(sheet.body, 16);
        sheet.show();
        host.loadModels(() -> {
            if (!sheet.dialog.isShowing()) return;
            boolean ready = host.hasModels();
            status.setText(ready ? "当前语言对已就绪 · 由 Google 翻译提供支持" : "下载需要网络，实际大小因语言而异");
            if (!ready) {
                sheet.button("下载所需语言包", () -> {
                    sheet.body.getChildAt(sheet.body.getChildCount() - 1).setVisibility(View.GONE);
                    status.setText("正在下载，可关闭此面板…");
                    Models.download(from, to).addOnCompleteListener(task -> host.runOnUiThread(() -> {
                        if (host.isDestroyed()) return;
                        String message = task.isSuccessful() ? "下载完成，可使用本地离线句译" : "下载失败，请检查网络后重试";
                        ui.toast(message);
                        status.setText(message);
                        host.loadModels(() -> {
                            host.changed();
                            if (sheet.dialog.isShowing()) packs();
                        });
                    }));
                });
            }
            for (int i = 1; i < Options.CODES.length; i++) {
                String code = Options.CODES[i];
                if (!host.installed.contains(code)) continue;
                ui.item(list, DOWNLOAD, Options.LANGUAGES[i], "管理", () -> removePack(code));
            }
        });
    }

    private void removePack(String code) {
        Ui.Sheet sheet = ui.new Sheet("移除离线句译包");
        String language = Options.LANGUAGES[java.util.Arrays.asList(Options.CODES).indexOf(code)];
        sheet.noteLine("移除后，涉及" + language + "的离线句译需要重新下载。个人术语和基础词库保存在本机。");
        sheet.button("移除" + language + "语言包", () -> {
            sheet.dismiss();
            Models.remove(code).addOnCompleteListener(host, result -> {
                ui.toast(result.isSuccessful() ? "已移除语言包" : "移除失败，请稍后重试");
                host.loadModels(host::changed);
            });
        });
        sheet.show();
    }

    private void typography() {
        Ui.Sheet sheet = ui.new Sheet("译文样式");
        TextView sample = ui.text("沙丘之外", 16, ui.ink, false);
        sample.setGravity(Gravity.CENTER);
        LinearLayout stage = ui.row();
        stage.setGravity(Gravity.CENTER);
        stage.setBackground(ui.round(0xFFC6AE96, 20));
        stage.addView(sample);
        ui.pad(sample, 12, 6);
        ui.add(sheet.body, stage, MATCH_PARENT, 98);
        int[] draft = {options.color(), options.size(), options.opacity()};
        Runnable update = () -> {
            int color = draft[0];
            sample.setTextColor(Options.INKS[color]);
            sample.setTextSize(draft[1]);
            sample.setBackground(ui.round((Options.SURFACES[color] & 0xFFFFFF) | (draft[2] * 255 / 100 << 24), 8));
        };
        update.run();
        ui.gap(sheet.body, 15);
        LinearLayout colors = ui.row();
        for (int i = 0; i < Options.COLORS.length; i++) {
            int color = i;
            TextView choice = ui.text(Options.COLORS[i], 14, Options.INKS[i], true);
            choice.setGravity(Gravity.CENTER);
            ui.tap(choice, Options.SURFACES[i], 14, () -> {
                draft[0] = color;
                for (int j = 0; j < colors.getChildCount(); j++) colors.getChildAt(j).setSelected(j == color * 2);
                update.run();
            });
            ui.flex(colors, choice, 46);
            if (i < 2) ui.gap(colors, 9);
        }
        sheet.body.addView(colors);
        slider(sheet, "字号", 11, 27, draft[1], " sp", n -> { draft[1] = n; update.run(); });
        slider(sheet, "背景不透明度", 40, 100, draft[2], "%", n -> { draft[2] = n; update.run(); });
        ui.gap(sheet.body, 12);
        sheet.button("应用样式", () -> {
            options.prefs.edit().putInt("color", draft[0]).putInt("size", draft[1]).putInt("opacity", draft[2]).apply();
            sheet.dismiss();
            host.changed();
        });
        sheet.show();
    }

    private void slider(Ui.Sheet sheet, String label, int min, int max, int value, String unit, java.util.function.IntConsumer update) {
        ui.gap(sheet.body, 17);
        LinearLayout title = ui.row();
        ui.flex(title, ui.text(label, 15, ui.ink, false), WRAP_CONTENT);
        TextView amount = ui.text(value + unit, 14, ui.sub, false);
        title.addView(amount);
        sheet.body.addView(title);
        SeekBar slider = new SeekBar(host);
        slider.setMin(min);
        slider.setMax(max);
        slider.setProgress(value);
        slider.setThumbTintList(ColorStateList.valueOf(ui.accent));
        slider.setProgressTintList(ColorStateList.valueOf(ui.accent));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int n, boolean user) { amount.setText(n + unit); update.accept(n); }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        ui.add(sheet.body, slider, MATCH_PARENT, 42);
    }

    private Set<String> exclusions() { return options.prefs.getStringSet("excluded", Collections.emptySet()); }

    private void excluded() {
        Ui.Sheet sheet = ui.new Sheet("排除应用");
        sheet.noteLine("在目标应用内点开译幕浮窗，选择「排除」。再次轻触下方条目即可恢复翻译。");
        if (exclusions().isEmpty()) sheet.noteLine("暂无排除项");
        for (String pkg : new TreeSet<>(exclusions())) {
            ui.item(sheet.body, null, pkg, "恢复", () -> {
                Set<String> current = new HashSet<>(exclusions());
                current.remove(pkg);
                options.prefs.edit().putStringSet("excluded", current).apply();
                host.changed();
                excluded();
            });
        }
        sheet.show();
    }

    private void privacy() {
        Ui.Sheet sheet = ui.new Sheet("数据与隐私");
        sheet.noteLine("无障碍服务由你手动开启。启动翻译后会读取前台窗口的可见内容和坐标。译文层会穿透触摸，浮窗与框选时的选区层接收手势。");
        sheet.noteLine("窗口图像在设备内识别，用后释放。跟随翻译的缓存保存在内存中，切换窗口、暂停或停止时清除。个人术语和设置保存在本机。");
        sheet.noteLine("离线引擎使用本地词库和已下载模型。大模型会将待译文字及匹配的术语发给你配置的接口。密钥通过 Android Keystore 加密存储。");
        sheet.noteLine("应用会跳过可识别的输入框、密码页面及部分敏感文本，图像中的私密信息可能无法识别。可在进入敏感页面前暂停翻译。即使框选，也需先在本机定位画面中的文字。");
        sheet.button("知道了", sheet::dismiss);
        sheet.show();
    }

    private void link(LinearLayout list, String label, String url) {
        ui.item(list, null, label, "打开", () -> {
            try { host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (RuntimeException e) { ui.toast("请安装浏览器以打开原文"); }
        });
    }

    void license() {
        Ui.Sheet sheet = ui.new Sheet("资源与许可");
        sheet.noteLine("译幕 1.0.0 · 英汉基础词库由 ECDICT 整理，另补充常用界面词组。图像文字识别使用 Google ML Kit，离线句译由 Google 翻译提供支持。");
        link(sheet.body, "ECDICT · 词库来源", "https://github.com/skywind3000/ECDICT");
        link(sheet.body, "ML Kit · 文字识别", "https://developers.google.com/ml-kit/vision/text-recognition/v2/android");
        link(sheet.body, "ML Kit · 设备端翻译", "https://developers.google.com/ml-kit/language/translation/android");
        try (BufferedReader license = new BufferedReader(new InputStreamReader(host.getAssets().open("ECDICT-LICENSE.txt"), StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = license.readLine()) != null) text.append(line).append('\n');
            sheet.noteLine(text.toString());
        } catch (java.io.IOException e) { sheet.noteLine("ECDICT · MIT License"); }
        sheet.show();
    }

    private void research() {
        Ui.Sheet sheet = ui.new Sheet("研究依据");
        sheet.noteLine("这些论文为识别和翻译策略提供设计依据。具体识别率与延迟取决于手机、应用和模型。轻触条目可读原文。");
        paper(sheet, "IWSLT 2020 · Arivazhagan 等", "Re-translation versus Streaming for Simultaneous Translation",
                "论文研究实时字幕中译文修订与延迟的取舍。译幕在英译中时先给出词库释义，整句译文就绪后更新当前画面，丢弃已离屏的整批请求。", "https://aclanthology.org/2020.iwslt-1.27/");
        paper(sheet, "CHI 2021 · Zhang 等", "Screen Recognition: Creating Accessibility Metadata for Mobile Applications from Pixels",
                "图像识别能补足不完整的界面语义。译幕优先读取文字节点，用窗口 OCR 补足未覆盖的文字。", "https://doi.org/10.1145/3411764.3445186");
        paper(sheet, "ACL 2023 · Fernandes 等", "When Does Translation Require Context? A Data-driven, Multilingual Exploration",
                "上下文可帮助判断指代和歧义。译幕将同屏待译文字按阅读顺序组合，保留每行的位置。", "https://aclanthology.org/2023.acl-long.36/");
        paper(sheet, "EMNLP 2023 · Wang 等", "Document-Level Machine Translation with Large Language Models",
                "借鉴多句联合翻译，大模型一次接收相邻文本并按编号返回，便于把译文贴回原位。", "https://aclanthology.org/2023.emnlp-main.1036/");
        paper(sheet, "WMT 2023 · Moslem 等", "Domain Terminology Integration into Machine Translation: Leveraging Large Language Models",
                "术语表可以引导领域用词。译幕优先采用整条命中的个人术语，并把相关词条提供给模型。", "https://aclanthology.org/2023.wmt-1.82/");
        sheet.show();
    }

    private void paper(Ui.Sheet sheet, String venue, String title, String note, String url) {
        LinearLayout block = ui.column();
        ui.pad(block, 15, 14);
        block.addView(ui.text(venue, 13, ui.accent, true));
        ui.gap(block, 5);
        block.addView(ui.text(title, 16, ui.ink, true));
        ui.gap(block, 7);
        block.addView(ui.note(note));
        ui.tap(block, ui.paper, 16, () -> {
            try { host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (RuntimeException e) { ui.toast("请安装浏览器以打开原文"); }
        });
        sheet.body.addView(block);
        ui.gap(sheet.body, 10);
    }
}
