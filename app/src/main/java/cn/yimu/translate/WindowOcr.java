package cn.yimu.translate;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.RequiresApi;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RequiresApi(34)
final class WindowOcr implements AutoCloseable {
    interface Listener { void onResult(List<ScreenText> lines, String warning); }
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final String language;
    private TextRecognizer recognizer;
    private List<ScreenText> previous = Collections.emptyList();
    private long fingerprint;
    private boolean hasPrevious;
    private volatile boolean closed;

    WindowOcr(String language) { this.language = language; }

    private TextRecognizer create() {
        return switch (language) {
            case "zh" -> TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
            case "ja" -> TextRecognition.getClient(new JapaneseTextRecognizerOptions.Builder().build());
            case "ko" -> TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());
            default -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        };
    }

    void capture(AccessibilityService service, ScreenText.Frame frame, Listener listener) {
        // Capturing the application window excludes our overlay even when it covers the original glyphs.
        try {
            service.takeScreenshotOfWindow(frame.window, service.getMainExecutor(),
                    new AccessibilityService.TakeScreenshotCallback() {
                        @Override public void onSuccess(AccessibilityService.ScreenshotResult shot) {
                            if (closed) { shot.getHardwareBuffer().close(); return; }
                            worker.execute(() -> process(shot, frame, listener));
                        }
                        @Override public void onFailure(int code) {
                            String reason = code == AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW
                                    ? "受保护窗口，画面识别已暂停" : "暂时无法识别窗口画面";
                            if (!closed) listener.onResult(Collections.emptyList(), reason);
                        }
                    });
        } catch (RuntimeException e) {
            listener.onResult(Collections.emptyList(), "当前窗口无法取图");
        }
    }

    private void process(AccessibilityService.ScreenshotResult shot, ScreenText.Frame frame, Listener listener) {
        Bitmap pixels = null;
        try (HardwareBuffer buffer = shot.getHardwareBuffer()) {
            if (closed) return;
            Bitmap hardware = Bitmap.wrapHardwareBuffer(buffer, shot.getColorSpace());
            if (hardware == null) throw new IllegalStateException();
            try { pixels = hardware.copy(Bitmap.Config.ARGB_8888, false); }
            finally { hardware.recycle(); }
            long hash = signature(pixels, frame);
            if (!hasPrevious || hash != fingerprint) {
                if (recognizer == null) recognizer = create();
                Text recognized = Tasks.await(recognizer.process(InputImage.fromBitmap(pixels, 0)));
                List<ScreenText> lines = new ArrayList<>();
                float sx = (float) frame.bounds.width() / pixels.getWidth();
                float sy = (float) frame.bounds.height() / pixels.getHeight();
                for (Text.TextBlock block : recognized.getTextBlocks()) {
                    for (Text.Line line : block.getLines()) {
                        Rect box = line.getBoundingBox();
                        String content = line.getText().trim();
                        if (box == null || !ScreenText.eligible(content, language)) continue;
                        Rect screen = new Rect(Math.round(box.left * sx), Math.round(box.top * sy),
                                Math.round(box.right * sx), Math.round(box.bottom * sy));
                        screen.offset(frame.bounds.left, frame.bounds.top);
                        lines.add(new ScreenText(screen, content));
                    }
                }
                previous = lines;
                fingerprint = hash;
                hasPrevious = true;
            }
            List<ScreenText> result = previous;
            main.post(() -> { if (!closed) listener.onResult(result, ""); });
        } catch (Exception e) {
            main.post(() -> { if (!closed) listener.onResult(Collections.emptyList(), "本地 OCR 暂时不可用"); });
        } finally {
            if (pixels != null) pixels.recycle();
        }
    }

    private long signature(Bitmap pixels, ScreenText.Frame frame) {
        long value = 31L * frame.window + frame.bounds.hashCode();
        int width = pixels.getWidth();
        int[] row = new int[width];
        for (int y = 0; y < pixels.getHeight(); y += 4) {
            pixels.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x += 4) value = value * 1000003 + row[x];
        }
        return value;
    }

    @Override public void close() {
        closed = true;
        worker.execute(() -> { if (recognizer != null) recognizer.close(); });
        worker.shutdown();
    }
}
