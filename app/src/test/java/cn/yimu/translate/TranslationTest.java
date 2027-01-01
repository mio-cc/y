package cn.yimu.translate;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.io.BufferedReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class TranslationTest {
    @Test public void bundledDictionaryAndTerminology() throws Exception {
        ByteBuffer data = ByteBuffer.wrap(Files.readAllBytes(Paths.get("src/main/assets/en_zh.lex")));
        try (BufferedReader phrases = Files.newBufferedReader(Paths.get("src/main/assets/interface.tsv"), StandardCharsets.UTF_8)) {
            Lexicon dictionary = new Lexicon(data, phrases);
            assertEquals(753815, dictionary.count());
            assertTrue(dictionary.definition("computer").contains("电脑"));
            assertNull(dictionary.definition("zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"));
            assertEquals("你好，世界", dictionary.translate("  Hello    WORLD ", Map.of()));
            assertEquals("专有译名", dictionary.translate("HELLO WORLD", Map.of("hello world", "专有译名")));
            assertEquals("出发！ 2026", dictionary.translate("Break camp！ 2026", Map.of("break camp", "出发")));
        }
    }

    @Test public void endpointAndRelevantTermsOnly() throws Exception {
        String url = "https://example.org/v1/chat/completions";
        assertEquals(url, CloudClient.endpoint("https://example.org").toString());
        assertEquals(url, CloudClient.endpoint(url + "/").toString());
        assertThrows(IllegalArgumentException.class, () -> CloudClient.endpoint("http://example.org"));
        assertThrows(IllegalArgumentException.class, () -> CloudClient.endpoint("https://example.org/?token=x"));
        JSONObject request = CloudClient.request("demo", "en", "zh", List.of("Visit North Bay", "Back"),
                Map.of("north bay", "北湾", "other", "其他"));
        JSONObject payload = new JSONObject(request.getJSONArray("messages").getJSONObject(1).getString("content"));
        assertEquals("北湾", payload.getJSONObject("glossary").getString("north bay"));
        assertFalse(payload.getJSONObject("glossary").has("other"));
        assertEquals("Back", payload.getJSONObject("lines").getString("1"));
    }

    @Test public void responseKeepsIdsAndRejectsPartialResults() throws Exception {
        List<String> source = List.of("Close", "Save");
        JSONObject message = new JSONObject().put("content", "{\"1\":\"保存\",\"0\":\"关闭\"}");
        JSONObject envelope = new JSONObject().append("choices", new JSONObject().put("message", message));
        Map<String, String> result = CloudClient.parse(envelope.toString(), source);
        assertEquals("保存", result.get("Save"));
        assertEquals("关闭", result.get("Close"));
        message.put("content", "{\"1\":\"保存\"}");
        assertThrows(JSONException.class, () -> CloudClient.parse(envelope.toString(), source));
        message.put("content", "{\"1\":\"保存\",\"0\":null}");
        assertThrows(JSONException.class, () -> CloudClient.parse(envelope.toString(), source));
    }
}
