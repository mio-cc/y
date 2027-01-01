package cn.yimu.translate;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import androidx.core.graphics.PathParser;

/** A shared, round-stroked 24-unit icon set. */
final class Glyph extends View {
    enum Symbol {
        BRAND("M1,4 Q1,3 2,3 H17 L14,7 H5 V15 L1,20 Z M23,20 Q23,21 22,21 H7 L10,17 H19 V9 L23,4 Z M4,21 L17,3 H20 L7,21 Z"),
        TRANSLATE("M3,8 V5 Q3,3 5,3 H9 M15,3 H19 Q21,3 21,5 V8 M3,16 V19 Q3,21 5,21 H9 M15,21 H19 Q21,21 21,19 V16 M7.6,16 L11.5,7 Q12,6 12.5,7 L16.4,16 M9,13 H15"),
        BOOK("M12,6 C10,4 6,3.6 2.5,4.5 V19 C6,18 10,18.5 12,20.3 C14,18.5 18,18 21.5,19 V4.5 C18,3.6 14,4 12,6 V20 M6,8.7 L8.8,9.1 M6,12.4 L8.8,12.8"),
        SLIDERS("M3,5 H6 M11,5 H21 M3,12 H14 M19,12 H21 M3,19 H7 M12,19 H21 M11,5 A2.5,2.5 0,1 1,6,5 A2.5,2.5 0,1 1,11,5 M19,12 A2.5,2.5 0,1 1,14,12 A2.5,2.5 0,1 1,19,12 M12,19 A2.5,2.5 0,1 1,7,19 A2.5,2.5 0,1 1,12,19"),
        ENGINE("M3,7 L12,2.5 L21,7 L12,11.5 Z M3,12 L12,16.5 L21,12 M3,17 L12,21.5 L21,17"),
        DISPLAY("M5,3.5 H19 Q22,3.5 22,6.5 V17.5 Q22,20.5 19,20.5 H5 Q2,20.5 2,17.5 V6.5 Q2,3.5 5,3.5 M6,9 H18 M6,15 H13"),
        AREA("M3,9 V5 Q3,3 5,3 H9 M15,3 H19 Q21,3 21,5 V9 M3,15 V19 Q3,21 5,21 H9 M15,21 H19 Q21,21 21,19 V15 M7,12 H17"),
        SWAP("M4,8 H19 L15,4 M20,16 H5 L9,20"),
        RIGHT("M9,5 L16,12 L9,19"), DOWN("M5,9 L12,16 L19,9"),
        PLUS("M5,12 H19 M12,5 V19"), CLOSE("M6,6 L18,18 M18,6 L6,18"),
        PLAY("M6.5,4 Q6.5,2.5 8,3.5 L20,11 Q21.5,12 20,13 L8,20.5 Q6.5,21.5 6.5,20 Z"),
        PAUSE("M7,5 V19 M17,5 V19"), STOP("M5,7 Q5,5 7,5 H17 Q19,5 19,7 V17 Q19,19 17,19 H7 Q5,19 5,17 Z"),
        EYE("M2,12 Q12,-3 22,12 Q12,27 2,12 Z M15,12 A3,3 0,1 1,9,12 A3,3 0,1 1,15,12"),
        EYE_OFF("M3,3 L21,21 M5.5,8.5 Q3,10 2,12 Q8,21 16,18 M9,6 Q16,3 22,12 L19,15"),
        SHIELD("M12,2 L21,6 V11 Q21,18 12,22 Q3,18 3,11 V6 Z M8,12 L11,15 L16,9"),
        CHECK("M4,12 L10,18 L20,6"), INFO("M22,12 A10,10 0,1 1,2,12 A10,10 0,1 1,22,12 M12,11 V17 M12,7 V7.4"),
        DOWNLOAD("M12,3 V15 M7,10 L12,15 L17,10 M3,15 V18 Q3,21 6,21 H18 Q21,21 21,18 V15"),
        SUN("M17,12 A5,5 0,1 1,7,12 A5,5 0,1 1,17,12 M12,2 V4 M12,20 V22 M2,12 H4 M20,12 H22 M5,5 L6.2,6.2 M17.8,17.8 L19,19 M19,5 L17.8,6.2 M6.2,17.8 L5,19"),
        SPEED("M3,18 A10,10 0,1 1,21,18 M12,14 L18,8 M14,14 A2,2 0,1 1,10,14 A2,2 0,1 1,14,14"),
        BAN("M22,12 A10,10 0,1 1,2,12 A10,10 0,1 1,22,12 M5,5 L19,19"),
        COPY("M9,9 H21 V21 H9 Z M15,5 V3 H3 V15 H5"),
        TEXT("M3,19 L9,4 L15,19 M5,14 H13 M17,8 H22 M19.5,8 V19 M17,19 H22"),
        SEARCH("M17,10 A7,7 0,1 1,3,10 A7,7 0,1 1,17,10 M15,15 L21,21"),
        SPARK("M10,4 Q11,12 18,13 Q11,14 10,22 Q9,14 2,13 Q9,12 10,4 Z M19,2 V8 M16,5 H22"),
        GUIDE("M6,3 H15 L20,8 V21 H4 V3 H6 M14,3 V9 H20 M8,12 H15 M8,16 H13");
        final Path path;
        Symbol(String data) { path = PathParser.createPathFromPathData(data); }
    }

    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Symbol symbol;
    private final float pixels;

    Glyph(Context context, Symbol symbol, int color, int size) {
        super(context);
        this.symbol = symbol;
        pixels = size * getResources().getDisplayMetrics().density;
        pen.setColor(color);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeWidth(symbol == Symbol.PAUSE ? 3.2f : 1.75f);
        if (symbol != Symbol.BRAND && symbol != Symbol.STOP && symbol != Symbol.PLAY) pen.setStyle(Paint.Style.STROKE);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.translate((getWidth() - pixels) * .5f, (getHeight() - pixels) * .5f);
        canvas.scale(pixels / 24f, pixels / 24f);
        canvas.drawPath(symbol.path, pen);
    }
}
