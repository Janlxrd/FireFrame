package com.fireframe.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;

import java.util.HashMap;
import java.util.Map;

// Turns any app icon into a white glyph, so every app on the dock matches.
// The icon is drawn at 128 pixels, split into "background" and "mark" by brightness (Otsu's
// threshold), and the mark becomes white with soft edges. Done once per app, then cached.
public class Glyphs {
    static final int N = 128;
    static final Map<String, Bitmap> cache = new HashMap<>();
    static final Map<String, Integer> colors = new HashMap<>();

    static Bitmap of(String key, Drawable icon) {
        Bitmap b = cache.get(key);
        if (b == null && icon != null) {
            try {
                b = make(icon);
            } catch (Exception e) {
                b = null;
            }
            if (b != null) cache.put(key, b);
        }
        return b;
    }

    static void forget(String key) {
        cache.remove(key);
        colors.remove(key);
    }

    static int color(String key, Drawable icon) {
        Integer known = colors.get(key);
        if (known != null) return known;
        int n = 32;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        icon.setBounds(0, 0, n, n);
        icon.draw(new Canvas(b));
        int[] px = new int[n * n];
        b.getPixels(px, 0, n, 0, 0, n, n);
        b.recycle();
        float[] weight = new float[12], hsv = new float[3];
        float[][] sum = new float[12][3];
        for (int p : px) {
            if (p >>> 24 < 200) continue;
            Color.colorToHSV(p, hsv);
            float w = hsv[1] * hsv[2];
            if (w < 0.2f) continue;
            int h = (int) (hsv[0] / 30) % 12;
            weight[h] += w;
            sum[h][0] += w * Color.red(p);
            sum[h][1] += w * Color.green(p);
            sum[h][2] += w * Color.blue(p);
        }
        int best = 0;
        for (int i = 1; i < 12; i++) if (weight[i] > weight[best]) best = i;
        int color = 0;
        if (weight[best] > n * n * 0.02f) {
            float r = sum[best][0] / weight[best], g = sum[best][1] / weight[best], bl = sum[best][2] / weight[best];
            float dim = Math.min(1, 125 / (0.299f * r + 0.587f * g + 0.114f * bl));
            color = Color.rgb(Math.round(r * dim), Math.round(g * dim), Math.round(bl * dim));
        }
        colors.put(key, color);
        return color;
    }

    static Bitmap make(Drawable icon) {
        Bitmap src = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(src);
        icon.setBounds(0, 0, N, N);
        icon.draw(c);
        int[] px = new int[N * N];
        src.getPixels(px, 0, N, 0, 0, N, N);
        src.recycle();

        float[] lum = new float[N * N], alpha = new float[N * N];
        int[] hist = new int[256];
        int opaque = 0, ring = 0, ringOpaque = 0;
        for (int i = 0; i < px.length; i++) {
            int p = px[i], a = p >>> 24;
            alpha[i] = a / 255f;
            // Colors come premultiplied from the canvas; undo that for the brightness.
            float r = (p >> 16) & 255, g = (p >> 8) & 255, bl = p & 255;
            if (a > 0 && a < 255) { r = r * 255 / a; g = g * 255 / a; bl = bl * 255 / a; }
            lum[i] = 0.299f * r + 0.587f * g + 0.114f * bl;
            boolean solid = a > 230;
            if (solid) { hist[Math.min(255, (int) lum[i])]++; opaque++; }
            int x = i % N, y = i / N;
            if (x < 8 || y < 8 || x >= N - 8 || y >= N - 8) { ring++; if (solid) ringOpaque++; }
        }
        if (opaque < 50) return null;
        int t = otsu(hist, opaque);
        float[] out = new float[N * N];

        if (ringOpaque > ring * 0.6f) {
            // A full-bleed icon: the mark is whatever's on the other side of the threshold from the edge.
            float edge = 0;
            int n = 0;
            for (int i = 0; i < px.length; i++) {
                int x = i % N, y = i / N;
                if ((x < 8 || y < 8 || x >= N - 8 || y >= N - 8) && alpha[i] > 0.9f) { edge += lum[i]; n++; }
            }
            boolean darkBackground = edge / n < t;
            for (int i = 0; i < out.length; i++) out[i] = ramp(darkBackground ? lum[i] - t : t - lum[i]) * alpha[i];
            // The icon's own border and rounded corners aren't part of the mark: drop the outer
            // margin and anything within a few pixels of transparency.
            boolean[] near = nearTransparent(alpha);
            for (int i = 0; i < out.length; i++) {
                int x = i % N, y = i / N;
                if (near[i] || x < 12 || y < 12 || x >= N - 12 || y >= N - 12) out[i] = 0;
            }
        } else {
            // A shape on transparency: a mark inside the shape if there's a clear one, else the shape.
            int dark = 0;
            float darkSum = 0, lightSum = 0;
            for (int v = 0; v < 256; v++) {
                if (v < t) { dark += hist[v]; darkSum += hist[v] * v; } else lightSum += hist[v] * v;
            }
            int light = opaque - dark;
            boolean split = dark > 0 && light > 0 && Math.abs(lightSum / light - darkSum / dark) > 60;
            boolean markIsDark = dark < light;
            int mark = 0;
            // The mark sits inside the shape, so nothing near the shape's edge belongs to it.
            boolean[] near = split ? nearTransparent(alpha) : null;
            if (split) for (int i = 0; i < out.length; i++) {
                out[i] = near[i] ? 0 : ramp(markIsDark ? t - lum[i] : lum[i] - t) * alpha[i];
                if (out[i] > 0.5f) mark++;
            }
            if (!split || mark < opaque * 0.04f || mark > opaque * 0.45f) {
                System.arraycopy(alpha, 0, out, 0, out.length);
            }
        }

        // White, cropped to the mark.
        int minX = N, minY = N, maxX = -1, maxY = -1;
        for (int i = 0; i < out.length; i++) {
            if (out[i] > 0.2f) {
                int x = i % N, y = i / N;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
            }
            px[i] = ((int) (out[i] * 255) << 24) | 0xFFFFFF;
        }
        if (maxX < 0) return null;
        // A logo with its name in small type underneath: keep the logo, the text is unreadable this small.
        int gapStart = -1, gapEnd = -1;
        for (int y = minY; y <= maxY; y++) {
            boolean empty = true;
            for (int x = minX; x <= maxX && empty; x++) if (out[y * N + x] > 0.2f) empty = false;
            if (empty && gapStart < 0) gapStart = y;
            if (!empty && gapStart >= 0 && gapEnd < 0) gapEnd = y;
        }
        if (gapStart > 0 && gapEnd > 0 && maxY - gapEnd + 1 < (gapStart - minY) * 0.35f) {
            maxY = gapStart - 1;
            minX = N;
            maxX = -1;
            for (int y = minY; y <= maxY; y++) for (int x = 0; x < N; x++) {
                if (out[y * N + x] > 0.2f) { if (x < minX) minX = x; if (x > maxX) maxX = x; }
            }
        }
        Bitmap all = Bitmap.createBitmap(px, N, N, Bitmap.Config.ARGB_8888);
        Bitmap cut = Bitmap.createBitmap(all, minX, minY, maxX - minX + 1, maxY - minY + 1);
        if (cut != all) all.recycle();
        return cut;
    }

    static boolean[] nearTransparent(float[] alpha) {
        boolean[] near = new boolean[N * N];
        for (int i = 0; i < alpha.length; i++) {
            if (alpha[i] >= 0.9f) continue;
            int x0 = i % N, y0 = i / N;
            for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
                int x = x0 + dx, y = y0 + dy;
                if (x >= 0 && y >= 0 && x < N && y < N) near[y * N + x] = true;
            }
        }
        return near;
    }

    // Soft edge across about 24 levels of brightness around the threshold.
    static float ramp(float v) {
        return Math.max(0, Math.min(1, v / 14f + 0.5f));
    }

    static int otsu(int[] hist, int total) {
        float sum = 0;
        for (int v = 0; v < 256; v++) sum += v * hist[v];
        float sumB = 0, best = -1;
        int wB = 0, t = 128;
        for (int v = 0; v < 256; v++) {
            wB += hist[v];
            if (wB == 0) continue;
            int wF = total - wB;
            if (wF == 0) break;
            sumB += v * hist[v];
            float mB = sumB / wB, mF = (sum - sumB) / wF;
            float between = (float) wB * wF * (mB - mF) * (mB - mF);
            if (between > best) { best = between; t = v + 1; }
        }
        return t;
    }
}
