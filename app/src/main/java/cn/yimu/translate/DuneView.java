package cn.yimu.translate;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import androidx.core.graphics.PathParser;

import java.util.Random;

/** Draw the preview's paper texture and landscape once at the measured aspect ratio. */
final class DuneView extends View {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static Bitmap cachedArt;

    DuneView(Context context) { super(context); }

    private void slope(Canvas canvas, String curve, int light, int shade, float x, float y, float x2, float y2) {
        Path path = PathParser.createPathFromPathData(curve + " L400,240 L0,240 Z");
        brush.setShader(new LinearGradient(x, y, x2, y2, light, shade, Shader.TileMode.CLAMP));
        canvas.drawPath(path, brush);
        brush.setShader(null);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        if (w == 0 || h == 0) return;
        int width = Math.min(1280, w), height = Math.min(790, h);
        if (cachedArt == null || cachedArt.getWidth() != width || cachedArt.getHeight() != height) {
            cachedArt = landscape(width, height);
        }
        android.graphics.BitmapShader texture = new android.graphics.BitmapShader(cachedArt, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        android.graphics.Matrix scale = new android.graphics.Matrix();
        scale.setScale((float) w / width, (float) h / height);
        texture.setLocalMatrix(scale);
        brush.setShader(texture);
    }

    private Bitmap landscape(int width, int height) {
        Bitmap art = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(art);
        c.scale(width / 400f, height / 220f);
        brush.setShader(new LinearGradient(30, 140, 392, -36, 0xFFF3E9DA, 0xFFC9B6A2, Shader.TileMode.CLAMP));
        c.drawPaint(brush);
        brush.setShader(new RadialGradient(300, 65, 152, 0x99FFF5DF, 0x00FFF5DF, Shader.TileMode.CLAMP));
        c.drawPaint(brush);
        brush.setShader(null);
        brush.setColor(0xFFFFF6DF);
        float sunY = 62;
        c.save();
        c.scale(1, (float) width / height * 220 / 400, 301, sunY);
        c.drawCircle(301, sunY, 24.5f, brush);
        c.restore();
        slope(c, "M0,143 C50,140 75,155 130,138 S200,112 230,112 S330,96 366,85 L400,80", 0xFFE7D8C6, 0xFFCAB49E, 70, 151, 390, 121);
        slope(c, "M0,153 Q45,129 92,142 C138,154 190,154 251,136 S352,100 400,110", 0xFFD8C1A9, 0xFFB89F88, 170, 123, 182, 170);
        slope(c, "M0,136 C69,145 79,163 158,159 C243,153 303,100 400,87", 0xFFE4CDB1, 0xFFB29479, 241, 130, 270, 184);
        slope(c, "M0,188 Q79,141 183,152 C287,163 293,120 400,94", 0xFFAE8A6D, 0xFF6D5241, 120, 175, 377, 108);
        slope(c, "M0,146 C65,152 128,184 220,152 C309,122 326,109 400,102", 0xFFECD5B7, 0xFFC09C7F, 240, 144, 262, 190);
        slope(c, "M0,183 C67,183 157,200 250,161 C313,134 335,111 400,102", 0xFF92735A, 0xFF4C3931, 258, 150, 287, 212);
        slope(c, "M0,153 C90,166 158,211 270,178 Q322,160 400,154", 0xFFD4B396, 0xFF9A775D, 112, 164, 125, 223);
        slope(c, "M0,163 C75,182 175,212 265,194 C321,183 385,175 400,174", 0xFFAC8A6D, 0xFF634C3F, 120, 171, 107, 236);
        slope(c, "M0,184 C135,228 236,220 400,174", 0xFF715542, 0xFF40322C, 241, 192, 248, 244);
        c.save();
        c.translate(300, 137.6f);
        brush.setColor(0x66342218);
        c.drawPath(PathParser.createPathFromPathData("M-1,0 L-27,11 L-19,9 L-22,11 L1,1 Z"), brush);
        brush.setColor(0xFF392B22);
        c.drawCircle(0, -12, 1.4f, brush);
        c.drawPath(PathParser.createPathFromPathData("M-1,-11 Q2,-12 2,-7 L2.4,-4 H1.6 L2,0 H1.1 L0,-4 L-1.8,1 H-3 L-1.3,-4 L-2.8,-4 Z"), brush);
        c.restore();
        brush.setColor(0xBB675344);
        for (int i = 0; i < 13; i++) {
            float t = i / 13f;
            c.drawOval(298 - t * 48, 139 + t * 21 + i % 2, 299.1f - t * 48, 139.6f + t * 21 + i % 2, brush);
        }
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(.94f);
        brush.setStrokeCap(Paint.Cap.ROUND);
        c.drawPath(PathParser.createPathFromPathData("M224,63 q4,-1 6,2 q1,-4 5,-5 M241,55 q3,0 4,2 q2,-3 5,-3 M248,69 q2,-1 3,1 q2,-3 4,-3"), brush);
        brush.setStyle(Paint.Style.FILL);
        int[] grain = new int[128 * 128];
        Random random = new Random(76);
        for (int i = 0; i < grain.length; i++) grain[i] = (random.nextInt(17) << 24) | (random.nextBoolean() ? 0xFFF7EC : 0x423024);
        Bitmap tile = Bitmap.createBitmap(grain, 128, 128, Bitmap.Config.ARGB_8888);
        brush.setShader(new android.graphics.BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        new Canvas(art).drawPaint(brush);
        brush.setShader(null);
        brush.setAlpha(255);
        return art;
    }

    @Override protected void onDraw(Canvas canvas) {
        float radius = 25 * getResources().getDisplayMetrics().density;
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, brush);
    }
}
