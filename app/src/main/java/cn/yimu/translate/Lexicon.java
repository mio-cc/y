package cn.yimu.translate;

import android.content.Context;
import android.content.res.AssetFileDescriptor;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Lexicon {
    private static final Pattern WORD = Pattern.compile("[a-zA-Z]+(?:['’-][a-zA-Z]+)*");
    private static final Pattern SPACE = Pattern.compile("\\s+");
    private static Lexicon instance;
    private final ByteBuffer index;
    private final Map<String, String> common = new HashMap<>();

    static synchronized Lexicon open(Context context) throws IOException {
        if (instance != null) return instance;
        try (AssetFileDescriptor fd = context.getAssets().openFd("en_zh.lex");
             FileInputStream input = new FileInputStream(fd.getFileDescriptor());
             BufferedReader reader = new BufferedReader(new InputStreamReader(
                     context.getAssets().open("interface.tsv"), StandardCharsets.UTF_8))) {
            instance = new Lexicon(input.getChannel().map(FileChannel.MapMode.READ_ONLY,
                    fd.getStartOffset(), fd.getLength()), reader);
            return instance;
        }
    }

    // A big-endian count and N+1 absolute offsets precede sorted UTF-8 key\0definition records.
    Lexicon(ByteBuffer data, BufferedReader phrases) throws IOException {
        index = data.asReadOnlyBuffer();
        String line;
        while ((line = phrases.readLine()) != null) {
            String[] pair = line.split("\t", 2);
            if (pair.length == 2) common.put(normalize(pair[0]), pair[1]);
        }
    }

    static String normalize(String value) {
        return SPACE.matcher(value.trim().replace('’', '\'')).replaceAll(" ").toLowerCase(Locale.ROOT);
    }

    int count() { return index.getInt(0); }

    String definition(String key) {
        String known = common.get(key);
        if (known != null) return known;
        if (key.isEmpty() || key.length() > 67) return null;
        int low = 0, high = count() - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            int start = index.getInt(4 + mid * 4);
            int i = 0;
            while (i < key.length() && index.get(start + i) == key.charAt(i)) i++;
            int diff = (i < key.length() ? key.charAt(i) : 0) - (index.get(start + i) & 0xff);
            if (diff < 0) high = mid - 1;
            else if (diff > 0) low = mid + 1;
            else {
                int pos = start + i + 1;
                byte[] value = new byte[index.getInt(8 + mid * 4) - pos];
                ByteBuffer reader = index.duplicate();
                reader.position(pos);
                reader.get(value);
                return new String(value, StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private String brief(String key) {
        String result = definition(key);
        if (result == null && key.endsWith("s")) result = definition(key.substring(0, key.length() - 1));
        if (result == null) return null;
        int end = result.indexOf('；');
        return end < 0 ? result : result.substring(0, end);
    }

    String translate(String source, Map<String, String> terms) {
        String normalized = normalize(source);
        String exact = terms.get(normalized);
        if (exact == null) exact = brief(normalized);
        if (exact != null) return exact;
        Matcher words = WORD.matcher(source);
        StringBuilder output = new StringBuilder();
        int end = 0;
        boolean translated = false;
        while (words.find()) {
            if (words.start() < end) continue;
            output.append(source, end, words.start());
            String key = normalize(words.group());
            String value = terms.get(key);
            int next = words.end();
            // Prefer complete phrases, without joining across punctuation or line breaks.
            int cursor = next;
            for (int n = 1; n < 5 && cursor < source.length() && source.charAt(cursor) == ' '; n++) {
                Matcher more = WORD.matcher(source).region(cursor + 1, source.length());
                if (!more.lookingAt()) break;
                cursor = more.end();
                String phrase = normalize(source.substring(words.start(), cursor));
                String match = terms.get(phrase);
                if (match == null && !terms.containsKey(key)) match = brief(phrase);
                if (match != null) {
                    value = match;
                    next = cursor;
                }
            }
            if (value == null) value = brief(key);
            if (value != null) translated = true;
            output.append(value == null ? words.group() : value);
            end = next;
        }
        if (!translated) return "";
        return output.append(source.substring(end)).toString().replaceAll("(?<=[一-鿿]) +(?=[一-鿿])", "");
    }
}
