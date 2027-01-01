package cn.yimu.translate;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.nl.translate.Translator;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Owned by one foreground window (or a single manual translation). State changes on the UI thread. */
final class TranslationSession implements AutoCloseable {
    private final Context context;
    private final String from, to, url, model, encryptedKey;
    private final boolean cloud, englishDictionary;
    private final Runnable change;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, String> terms;
    private CloudClient client;
    private List<String> inFlight = Collections.emptyList();
    private final ExecutorService lookup = Executors.newSingleThreadExecutor();
    private final ExecutorService inference = Executors.newSingleThreadExecutor();
    private final LruCache<String, String> local = new LruCache<>(750);
    private final LruCache<String, String> refined = new LruCache<>(750);
    private final Set<String> visible = new LinkedHashSet<>();
    private final Runnable refine = this::refineBatch;
    private boolean lookingUp, translating, scheduled, onDevice;
    private volatile boolean closed;
    private long retryAfter;
    private String error = "";
    private Translator translator;

    TranslationSession(Context context, Options options, Runnable change) {
        this.context = context.getApplicationContext();
        this.change = change;
        from = options.from();
        to = options.to();
        englishDictionary = options.dictionaryPair();
        cloud = options.cloud();
        url = options.url();
        model = options.model();
        encryptedKey = options.encryptedKey();
        terms = options.glossary();
        if (!cloud) {
            Models.installed().addOnSuccessListener(installed -> {
                if (closed || !installed.contains(from) || !installed.contains(to)) return;
                onDevice = true;
                schedule();
                change.run();
            });
        }
    }

    String result(String raw) {
        String preferred = preferredTerm(raw);
        if (preferred != null) return preferred;
        String text = refined.get(raw);
        if (text == null) text = local.get(raw);
        return text == null ? "" : text;
    }

    private String preferredTerm(String text) {
        return terms.isEmpty() ? null : terms.get(Lexicon.normalize(text));
    }

    String status() {
        if (!error.isEmpty()) return error;
        if (translating || scheduled) return cloud ? "大模型翻译中…" : "本机翻译中…";
        if (lookingUp) return "正在查词…";
        if (cloud) return "大模型 · " + model;
        if (onDevice) return "离线句译";
        return englishDictionary ? "离线词库 · 词组释义" : "个人术语 · 可下载句译包";
    }

    void submit(Collection<String> sources) {
        if (closed) return;
        visible.clear();
        visible.addAll(sources);
        if (client != null && Collections.disjoint(inFlight, visible)) {
            client.close();
            client = null;
            inFlight = Collections.emptyList();
        }
        if (!lookingUp && englishDictionary) lookupBatch();
        schedule();
    }

    private void lookupBatch() {
        List<String> missing = new ArrayList<>();
        for (String text : visible) {
            if (local.get(text) == null && preferredTerm(text) == null) missing.add(text);
        }
        if (missing.isEmpty()) return;
        lookingUp = true;
        lookup.execute(() -> {
            Map<String, String> found = new LinkedHashMap<>();
            try {
                Lexicon dictionary = Lexicon.open(context);
                for (String text : missing) {
                    if (closed) return;
                    found.put(text, dictionary.translate(text, terms));
                }
            } catch (IOException e) {
                for (String text : missing) found.put(text, "");
            }
            handler.post(() -> {
                if (closed) return;
                lookingUp = false;
                found.forEach(local::put);
                lookupBatch();
                change.run();
            });
        });
    }

    // A single outstanding batch keeps rapid scrolling from creating a queue of old screens.
    private List<String> pending() {
        List<String> batch = new ArrayList<>();
        int length = 0;
        for (String text : visible) {
            if (refined.get(text) != null || preferredTerm(text) != null) continue;
            if (!batch.isEmpty() && (length + text.length() > 2200 || batch.size() >= (cloud ? 18 : 5))) break;
            batch.add(text);
            length += text.length();
        }
        return batch;
    }

    private void schedule() {
        if ((!cloud && !onDevice) || translating || scheduled || pending().isEmpty()) return;
        scheduled = true;
        long delay = Math.max(cloud ? 170 : 35, retryAfter - SystemClock.elapsedRealtime());
        handler.postDelayed(refine, delay);
    }

    private void refineBatch() {
        scheduled = false;
        List<String> batch = pending();
        if (closed) return;
        if (batch.isEmpty()) { change.run(); return; }
        CloudClient current = cloud ? new CloudClient() : null;
        client = current;
        inFlight = batch;
        translating = true;
        inference.execute(() -> {
            Map<String, String> output = new LinkedHashMap<>();
            String failure = "";
            try {
                if (cloud) {
                    String key = KeyVault.decrypt(encryptedKey, url);
                    output.putAll(current.translate(url, model, key, from, to, batch, terms));
                } else {
                    if (translator == null) translator = Models.translator(from, to);
                    for (String text : batch) {
                        if (closed) return;
                        output.put(text, Tasks.await(translator.translate(text), 12, TimeUnit.SECONDS));
                    }
                }
            } catch (Exception e) {
                failure = cloud ? CloudClient.error(e) : "离线句译失败，请检查语言包";
            }
            String message = failure;
            handler.post(() -> {
                if (closed) return;
                translating = false;
                if (current == client) {
                    output.forEach(refined::put);
                    error = message;
                } else error = "";
                client = null;
                inFlight = Collections.emptyList();
                if (error.isEmpty()) schedule();
                else retryAfter = SystemClock.elapsedRealtime() + 20000;
                // Draw only the latest geometry. The original batch may have scrolled away.
                change.run();
            });
        });
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        handler.removeCallbacksAndMessages(null);
        if (client != null) client.close();
        lookup.shutdownNow();
        inference.execute(() -> { if (translator != null) translator.close(); });
        inference.shutdown();
        visible.clear();
        local.evictAll();
        refined.evictAll();
    }
}
