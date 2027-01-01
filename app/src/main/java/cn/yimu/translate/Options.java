package cn.yimu.translate;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.LinkedHashMap;
import java.util.Map;

final class Options {
    static final String[] CODES = {"en", "zh", "ja", "ko", "fr", "de", "es", "it", "pt"};
    static final String[] LANGUAGES = {"英语", "简体中文", "日语", "韩语", "法语", "德语", "西班牙语", "意大利语", "葡萄牙语"};
    static final String[] MODES = {"覆盖原文", "双语对照", "底部字幕"};
    static final String[] CAPTURE = {"智能识别", "界面文字", "画面 OCR"};
    static final String[] SPEEDS = {"灵敏", "均衡", "省电"};
    static final String[] COLORS = {"暖白", "墨黑", "浅褐"};
    static final String[] THEMES = {"跟随系统", "浅色", "深色"};
    static final int[] SURFACES = {0xFFFFFCF6, 0xFF282522, 0xFFE5D8CA};
    static final int[] INKS = {0xFF27231F, 0xFFFFFBF4, 0xFF362718};
    static final boolean WINDOW_OCR = Build.VERSION.SDK_INT >= 34;
    static final String DEFAULT_URL = "https://api.openai.com/v1";
    static final String DEFAULT_MODEL = "gpt-4o-mini";

    final SharedPreferences prefs;
    private final Context context;

    Options(Context context) {
        this.context = context.getApplicationContext();
        prefs = this.context.getSharedPreferences("yimu", Context.MODE_PRIVATE);
    }

    int source() { return prefs.getInt("source", 0); }
    int target() { return prefs.getInt("target", 1); }
    int mode() { return prefs.getInt("mode", 1); }
    int capture() { return WINDOW_OCR ? prefs.getInt("capture", 0) : 1; }
    int speed() { return prefs.getInt("speed", 1); }
    int color() { return prefs.getInt("color", 0); }
    int theme() { return prefs.getInt("theme", 0); }
    int size() { return prefs.getInt("size", 16); }
    int opacity() { return prefs.getInt("opacity", 96); }
    boolean cloud() { return prefs.getBoolean("cloud", false); }
    boolean dictionaryPair() { return source() == 0 && target() == 1; }
    String from() { return CODES[source()]; }
    String to() { return CODES[target()]; }
    String pair() { return LANGUAGES[source()] + "  →  " + LANGUAGES[target()]; }
    String url() { return prefs.getString("url", DEFAULT_URL); }
    String model() { return prefs.getString("model", DEFAULT_MODEL); }
    String encryptedKey() { return prefs.getString("secret", ""); }
    String engine() { return cloud() ? "大模型" : "本地离线"; }

    void setPair(int source, int target) {
        prefs.edit().putInt("source", source).putInt("target", target).apply();
    }

    void set(String key, int value) { prefs.edit().putInt(key, value).apply(); }

    SharedPreferences terms() {
        return context.getSharedPreferences("terms_" + from() + "_" + to(), Context.MODE_PRIVATE);
    }

    Map<String, String> glossary() {
        Map<String, String> map = new LinkedHashMap<>();
        for (Map.Entry<String, ?> item : terms().getAll().entrySet()) {
            map.put(item.getKey(), (String) item.getValue());
        }
        return map;
    }
}
