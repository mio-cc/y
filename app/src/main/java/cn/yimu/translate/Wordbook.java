package cn.yimu.translate;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.text.InputFilter;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static cn.yimu.translate.Glyph.Symbol.*;

final class Wordbook {
    private final MainActivity host;
    private final Ui ui;
    private final Options options;
    private TranslationSession session;
    private EditText input;
    private TextView result, detail;
    private String draft = "";
    private int lookupId;

    Wordbook(MainActivity host, Ui ui) {
        this.host = host;
        this.ui = ui;
        options = host.options;
    }

    void show(LinearLayout body) {
        if (input != null) draft = input.getText().toString();
        close();
        LinearLayout header = host.header(body, "词库");
        TextView add = ui.text("＋ 添加术语", 14, ui.accent, true);
        ui.pad(add, 13, 8);
        ui.tap(add, ui.haze, 18, () -> edit(null, "", ""));
        header.addView(add);
        ui.add(body, host.languages(), MATCH_PARENT, 64);
        ui.gap(body, 14);
        LinearLayout box = ui.card();
        ui.pad(box, 16, 16);
        input = ui.field("输入单词、短语或句子", draft, true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1400)});
        box.addView(input);
        ui.gap(box, 14);
        LinearLayout tools = ui.row();
        TextView hint = ui.text(options.cloud() ? "大模型 · 联网" : options.dictionaryPair() ? "英汉词库 · 本机" : "离线句译", 13, ui.sub, false);
        ui.flex(tools, hint, WRAP_CONTENT);
        ui.add(tools, ui.action("查询", SEARCH, true, this::lookup), 100, 48);
        box.addView(tools);
        result = ui.text("", 19, ui.ink, false);
        result.setTextIsSelectable(true);
        result.setLineSpacing(ui.dp(4), 1);
        LinearLayout output = ui.row();
        ui.flex(output, result, WRAP_CONTENT);
        ui.add(output, ui.iconButton(COPY, ui.accent, "复制结果", () -> {
            if (result.getText().length() == 0) return;
            host.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("译文", result.getText()));
            ui.toast("已复制译文");
        }), 42, 44);
        ui.add(output, ui.iconButton(PLUS, ui.accent, "存为术语", () -> edit(null, draft, result.getText().toString())), 42, 44);
        output.setVisibility(android.view.View.GONE);
        box.addView(output);
        detail = ui.note("");
        detail.setVisibility(android.view.View.GONE);
        box.addView(detail);
        body.addView(box);
        ui.heading(body, "离线资源");
        LinearLayout packs = ui.card();
        ui.item(packs, BOOK, "英汉基础词库", "753,815 条", host.settings::license);
        ui.item(packs, DOWNLOAD, "离线句译包", host.hasModels() ? "已就绪" : "管理", host.settings::packs);
        body.addView(packs);
        Map<String, String> terms = new TreeMap<>(options.glossary());
        ui.heading(body, "个人术语 · " + terms.size());
        if (terms.isEmpty()) {
            TextView empty = ui.note("为当前语言对添加人名、地名或常用短语。整条匹配时优先使用你的译法。");
            ui.pad(empty, 17, 17);
            empty.setBackground(ui.round(ui.surface, 18));
            body.addView(empty);
        } else {
            LinearLayout list = ui.card();
            terms.forEach((key, value) -> ui.item(list, null, key, value, () -> edit(key, key, value)));
            body.addView(list);
        }
    }

    private void lookup() {
        draft = input.getText().toString().trim();
        if (draft.isEmpty()) { input.requestFocus(); ui.toast("请输入要查询的文字"); return; }
        close();
        int token = lookupId;
        ((LinearLayout) result.getParent()).setVisibility(android.view.View.VISIBLE);
        detail.setVisibility(android.view.View.VISIBLE);
        result.setText("");
        detail.setText("查询中…");
        if (!options.cloud() && !host.hasModels() && !options.dictionaryPair() && !options.terms().contains(Lexicon.normalize(draft))) {
            detail.setText("此语言对需要离线句译包或大模型");
            host.settings.packs();
            return;
        }
        if (options.dictionaryPair() && !options.cloud() && !host.hasModels()) {
            String query = draft;
            Map<String, String> terms = options.glossary();
            host.worker.execute(() -> {
                String value;
                try {
                    Lexicon lexicon = Lexicon.open(host);
                    String key = Lexicon.normalize(query);
                    value = terms.get(key);
                    if (value == null) value = lexicon.definition(key);
                    if (value == null) value = lexicon.translate(query, terms);
                } catch (Exception e) { value = ""; }
                String response = value;
                host.runOnUiThread(() -> {
                    if (token != lookupId) return;
                    result.setText(response);
                    detail.setText(response.isEmpty() ? "未收录此词，可手动添加术语" : "本地词库 · 词组释义");
                });
            });
        } else {
            session = new TranslationSession(host, options, this::display);
            session.submit(Collections.singletonList(draft));
            display();
        }
    }

    private void display() {
        if (session == null) return;
        result.setText(session.result(draft));
        detail.setText(session.status());
    }

    private void edit(String old, String source, String target) {
        Ui.Sheet sheet = ui.new Sheet(old == null ? "添加术语" : "编辑术语");
        sheet.noteLine(options.pair());
        EditText key = ui.field("原文", source, false);
        EditText value = ui.field("指定译法", target, false);
        sheet.body.addView(key);
        ui.gap(sheet.body, 10);
        sheet.body.addView(value);
        ui.gap(sheet.body, 18);
        sheet.button("保存术语", () -> {
            String k = Lexicon.normalize(key.getText().toString());
            String v = value.getText().toString().trim();
            if (k.isEmpty() || v.isEmpty()) { ui.toast("请填写原文和译法"); return; }
            if (k.length() > 160 || v.length() > 240) { ui.toast("原文限 160 字，译法限 240 字"); return; }
            if (!k.equals(old) && options.terms().contains(k)) { ui.toast("已有该术语，请从词库编辑"); return; }
            android.content.SharedPreferences.Editor editor = options.terms().edit();
            if (old != null) editor.remove(old);
            editor.putString(k, v).apply();
            sheet.dismiss();
            host.changed();
        });
        if (old != null) {
            ui.gap(sheet.body, 10);
            ui.add(sheet.body, ui.action("删除术语", null, false, () -> {
                options.terms().edit().remove(old).apply();
                sheet.dismiss();
                host.changed();
            }), MATCH_PARENT, 52);
        }
        sheet.show();
    }

    void close() {
        lookupId++;
        if (session != null) session.close();
        session = null;
    }
}
