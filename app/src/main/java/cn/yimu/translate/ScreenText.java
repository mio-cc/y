package cn.yimu.translate;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

final class ScreenText {
    private static final Pattern LATIN = Pattern.compile("[\\p{IsLatin}]");
    private static final Pattern CHINESE = Pattern.compile("[\\p{IsHan}]");
    private static final Pattern JAPANESE = Pattern.compile("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]");
    private static final Pattern KOREAN = Pattern.compile("[\\p{IsHangul}]");
    private static final Pattern PERSONAL = Pattern.compile("(?i)https?://|www\\.|\\S+@\\S+\\.\\S+|(?:\\d[ -]?){12,}|\\b(?:otp|verification code|one.time (?:code|password))\\b|验证码|認証コード|인증번호|[A-Za-z0-9_/-]{40,}");

    final Rect box;
    final String source;

    ScreenText(Rect box, String source) {
        this.box = new Rect(box);
        this.source = source;
    }

    static boolean eligible(String text, String language) {
        if (text.isEmpty() || text.length() > 1400 || PERSONAL.matcher(text).find()) return false;
        Pattern script = switch (language) {
            case "zh" -> CHINESE;
            case "ja" -> JAPANESE;
            case "ko" -> KOREAN;
            default -> LATIN;
        };
        return script.matcher(text).find();
    }

    static final class Frame {
        final String app;
        final int window;
        final Rect bounds = new Rect();
        final Rect scroller = new Rect();
        final List<ScreenText> nodes = new ArrayList<>();
        final List<Rect> edits = new ArrayList<>();
        boolean password, incomplete;

        Frame(String app, int window) {
            this.app = app;
            this.window = window;
        }

        // An app can replace a whole screen without changing the Android window ID.
        boolean replaced(Frame prior) {
            if (prior.nodes.isEmpty()) return !nodes.isEmpty();
            if (nodes.isEmpty()) return true;
            HashSet<String> text = new HashSet<>();
            for (ScreenText node : nodes) text.add(node.source);
            int kept = 0;
            for (ScreenText node : prior.nodes) if (text.contains(node.source)) kept++;
            return kept * 2 < prior.nodes.size();
        }

        // Reuse the known positions between the scroll event and the next accessibility tree.
        List<ScreenText> followScroll(List<ScreenText> lines, Rect area, int dx, int dy) {
            if (dx == 0 && dy == 0) return Collections.emptyList();
            Rect viewport = scroller.isEmpty() ? bounds : scroller;
            List<ScreenText> moved = new ArrayList<>(lines.size());
            for (ScreenText line : lines) {
                Rect box = new Rect(line.box);
                if (viewport.contains(box.centerX(), box.centerY())) {
                    box.offset(-dx, -dy);
                    if (!viewport.contains(box.centerX(), box.centerY())) continue;
                }
                if (inArea(box, area)) moved.add(new ScreenText(box, line.source));
            }
            return moved;
        }

        List<ScreenText> combine(List<ScreenText> pixels, Rect area, int mode) {
            if (password) return Collections.emptyList();
            List<ScreenText> result = new ArrayList<>();
            if (mode != 2) {
                for (ScreenText node : nodes) {
                    if (inArea(node.box, area) && !overlaps(result, node.box)) result.add(node);
                }
            }
            if (mode != 1 && !incomplete) {
                for (ScreenText line : pixels) {
                    if (!inArea(line.box, area) || overlaps(result, line.box)) continue;
                    boolean input = false;
                    for (Rect edit : edits) if (Rect.intersects(edit, line.box)) input = true;
                    if (!input && result.size() < 96) result.add(line);
                }
            }
            result.sort((a, b) -> a.box.top == b.box.top ? Integer.compare(a.box.left, b.box.left) : Integer.compare(a.box.top, b.box.top));
            return result;
        }

        private boolean inArea(Rect box, Rect area) {
            return area == null || area.contains(box.centerX(), box.centerY());
        }

        private boolean overlaps(List<ScreenText> visible, Rect box) {
            for (ScreenText other : visible) {
                Rect b = other.box;
                if (!Rect.intersects(box, b)) continue;
                int width = Math.min(box.right, b.right) - Math.max(box.left, b.left);
                int height = Math.min(box.bottom, b.bottom) - Math.max(box.top, b.top);
                if (width * height > Math.min(box.width() * box.height(), b.width() * b.height()) * 0.52f) return true;
            }
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    static Frame read(AccessibilityNodeInfo root, String language, String self, java.util.Set<String> excluded) {
        if (root == null) return null;
        String pkg = String.valueOf(root.getPackageName());
        if (self.equals(pkg) || pkg.equals("null") || pkg.equals("android") || pkg.equals("com.android.systemui") ||
                pkg.endsWith(".permissioncontroller") || pkg.endsWith(".packageinstaller") || excluded.contains(pkg)) {
            root.recycle();
            return null;
        }
        Frame frame = new Frame(pkg, root.getWindowId());
        AccessibilityWindowInfo window = root.getWindow();
        if (window != null) {
            window.getBoundsInScreen(frame.bounds);
            boolean application = window.getType() == AccessibilityWindowInfo.TYPE_APPLICATION;
            window.recycle();
            if (!application) { root.recycle(); return null; }
        } else root.getBoundsInScreen(frame.bounds);
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int budget = 550;
        while (!queue.isEmpty()) {
            AccessibilityNodeInfo node = queue.removeFirst();
            try {
                if (node.isPassword() && node.isVisibleToUser()) {
                    frame.password = true;
                    continue;
                }
                if (frame.password) continue;
                if (node.isVisibleToUser()) {
                    Rect box = new Rect();
                    node.getBoundsInScreen(box);
                    if (node.isScrollable() && box.width() * box.height() > frame.scroller.width() * frame.scroller.height()) {
                        frame.scroller.set(box);
                    }
                    if (node.isEditable()) frame.edits.add(box);
                    else if (box.width() > 6 && box.height() > 6 && node.getText() != null && frame.nodes.size() < 96) {
                        String text = node.getText().toString().trim();
                        if (eligible(text, language) && box.intersect(frame.bounds)) frame.nodes.add(new ScreenText(box, text));
                    }
                }
                if (node.isEditable()) continue;
                for (int i = 0; i < node.getChildCount(); i++) {
                    if (--budget < 0) { frame.incomplete = true; break; }
                    AccessibilityNodeInfo child = node.getChild(i);
                    if (child != null) queue.add(child);
                }
            } finally { node.recycle(); }
        }
        return frame;
    }
}
