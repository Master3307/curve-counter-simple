package com.korbi.simplecurvecounter.tracking;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;

import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.PathParser;

import com.korbi.simplecurvecounter.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a home screen widget exactly like the app: its font (widgets can't load one by themselves),
 * colours, bordered counters, total bar and mountains. Everything is laid out for the size the user
 * dragged the widget to: small = the numbers, large = the whole ride screen. All sizes in dp.
 */
final class WidgetArt {
    /** the picture, and where its buttons are (dp) */
    static final class Result {
        Bitmap bitmap;
        final List<RectF> places = new ArrayList<>();
        final List<String> actions = new ArrayList<>();
        /** texts without room, for the test */
        final List<String> leftOut = new ArrayList<>();
    }

    // src/styles.css
    private static final int[] LIGHT = {0xFFF3F1EA, 0xFFFFFFFF, 0xFFEBE8DF, 0xFF15171A, 0xFF555A62, 0xFFD6D2C6, 0xFF1C5BD0, 0xFFE3ECFC, 0xFFC8480C, 0xFFFDEBE0, 0xFF17803A, 0xFFC0262D, 0xFFD9D4C4, 0xFFCFC8B4, 0xFFC4BCA5, 0x59FFD76A};
    private static final int[] DARK = {0xFF121418, 0xFF1C1F25, 0xFF262A31, 0xFFF4F2EC, 0xFFA6ACB6, 0xFF30353D, 0xFF6AA5FF, 0xFF17243B, 0xFFFF8F45, 0xFF3A2216, 0xFF25A24D, 0xFFE0444B, 0xFF1D2129, 0xFF20252E, 0xFF252A34, 0x2EE7E3D6};
    private static final int BG = 0, SURFACE = 1, SOFT = 2, INK = 3, MUTED = 4, LINE = 5, LEFT = 6, LEFT_SOFT = 7, RIGHT = 8, RIGHT_SOFT = 9, GO = 10, STOP = 11, FAR = 12, MID = 13, NEAR = 14, SUN = 15;
    private static final int SIGNAL = 0xFFFFC21A, SIGNAL_INK = 0xFF1B1600, BRAND = 0xFFF2A922;

    // src/ui/icons.tsx, src/ui/Scenery.tsx
    private static final String ARROW_LEFT = "M17 21v-7a7 7 0 0 0-7-7H6M9 3L5 7l4 4";
    private static final String ARROW_RIGHT = "M7 21v-7a7 7 0 0 1 7-7h4M15 3l4 4-4 4";
    private static final String LIST = "M9 6h11M9 12h11M9 18h11M4.5 6h0.01M4.5 12h0.01M4.5 18h0.01";
    private static final String HILLS_FAR = "M0 120 L30 92 L52 104 L88 60 L118 92 L150 70 L186 98 L222 52 L258 90 L290 74 L326 100 L360 66 L400 96 V170 H0Z";
    private static final String SNOW = "M88 60 L80 70 L90 68 L96 74 Z M222 52 L213 64 L224 61 L231 68 Z M360 66 L352 76 L362 74 L367 79 Z";
    private static final String HILLS_MID = "M0 132 C40 110 70 118 104 104 C140 90 170 116 206 108 C246 98 270 86 306 102 C340 116 370 104 400 110 V170 H0Z";
    private static final String ROAD = "M60 160 C90 150 140 148 150 140 C162 130 120 128 132 120 C146 112 196 116 214 108";
    private static final String HILLS_NEAR = "M0 146 C60 132 110 150 170 140 C230 130 280 150 340 138 C366 133 386 136 400 140 V170 H0Z";

    private static final float GAP = 8;

    private final Context c;
    private final Canvas canvas;
    private final int[] color;
    /** the app's text size setting: 1, 1.15 or 1.3 */
    private final float text;
    private final boolean scenery;
    /** see-through background */
    private final boolean clear;
    /** the optional part: rides button (Start), start button (Ride), map (Last) */
    private final boolean extra;
    private final JSONObject words;
    private final Result result;

    private WidgetArt(Context c, Canvas canvas, int[] color, JSONObject state, Result result) {
        this.c = c;
        this.canvas = canvas;
        this.color = color;
        this.result = result;
        JSONObject look = object(state, "look");
        text = (float) look.optDouble("textScale", 1);
        clear = look.optBoolean("clear", false);
        scenery = !clear && look.optBoolean("scenery", true);
        extra = look.optBoolean("extra", true);
        words = object(state, "words");
    }

    private static JSONObject object(JSONObject o, String key) {
        JSONObject x = o.optJSONObject(key);
        return x != null ? x : new JSONObject();
    }

    /** @param scale picture pixels per dp */
    static Result draw(Context c, String kind, JSONObject state, boolean dark, float w, float h, float scale) {
        Result r = new Result();
        r.bitmap = Bitmap.createBitmap(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(r.bitmap);
        canvas.scale(scale, scale);
        WidgetArt a = new WidgetArt(c, canvas, dark ? DARK : LIGHT, state, r);
        // nothing drawn may leave the rounded card
        Path card = new Path();
        card.addRoundRect(new RectF(0, 0, w, h), 24, 24, Path.Direction.CW);
        canvas.clipPath(card);
        JSONObject s = object(state, kind);
        RectF all = new RectF(0, 0, w, h);
        switch (kind) {
            case "Start":
                a.start(s, all);
                break;
            case "Ride":
                a.ride(s, object(state, "Start"), all);
                break;
            case "Last":
                a.last(s, all);
                break;
            default:
                a.all(s, all);
        }
        a.edge(card);
        return r;
    }

    // -------------------------------------------------------------------------------------------
    // the four widgets

    private void start(JSONObject s, RectF r) {
        page(r);
        RectF in = inset(r, r.width() < 110 || r.height() < 80 ? 6 : 10);
        if (!extra || (in.width() < 170 && in.height() < 130)) { // only room for the one button that matters
            startButton(s, in);
        } else if (in.height() < 130) {
            float side = Math.min(92, in.width() * 0.3f);
            startButton(s, new RectF(in.left, in.top, in.right - side - GAP, in.bottom));
            ridesButton(s, new RectF(in.right - side, in.top, in.right, in.bottom));
        } else {
            float top = in.top;
            if (in.height() >= 190 && in.width() >= 100) {
                status(object(s, "status"), new RectF(in.left, top, in.right, top + 44 * text));
                top += 44 * text + GAP;
            }
            float low = Math.min(72, (in.bottom - top) * 0.36f);
            // very tall: the button stays a button, the mountains get the rest
            startButton(s, new RectF(in.left, Math.max(top, in.bottom - low - GAP - 150), in.right, in.bottom - low - GAP));
            ridesButton(s, new RectF(in.left, in.bottom - low, in.right, in.bottom));
        }
    }

    private void ride(JSONObject s, JSONObject button, RectF r) {
        page(r);
        RectF in = inset(r, r.height() < 90 ? 6 : 10);
        int left = s.optInt("left");
        int right = s.optInt("right");
        float h = in.height();
        if (in.width() < 100) {
            column(s, r, true);
            return;
        }
        // the counters always; the other parts of the ride screen join in this order when there is room
        float need = 58 + GAP;
        float statusH = 40 * text, totalH = 48 * text, tilesH = 56 * text, buttonH = 68;
        boolean status = h >= need + statusH;
        need += statusH + GAP;
        boolean total = h >= (need += 34) + totalH;
        need += totalH + GAP;
        boolean tiles = h >= (need += 20) + tilesH && in.width() >= 150;
        need += tilesH + GAP;
        boolean start = extra && h >= need + buttonH;

        float top = in.top;
        float bottom = in.bottom;
        if (status) {
            status(s, new RectF(in.left, top, in.right, top + statusH));
            top += statusH + GAP;
        }
        if (start) {
            startButton(button, new RectF(in.left, bottom - buttonH, in.right, bottom));
            bottom -= buttonH + GAP;
        }
        if (tiles) {
            float half = (in.width() - GAP) / 2;
            tile(words.optString("time"), s.optString("time"), new RectF(in.left, bottom - tilesH, in.left + half, bottom));
            tile(words.optString("distance"), s.optString("distance"), new RectF(in.right - half, bottom - tilesH, in.right, bottom));
            bottom -= tilesH + GAP;
        }
        if (total) {
            totalBar(left + right, new RectF(in.left, bottom - totalH, in.right, bottom));
            bottom -= totalH + GAP;
        }
        // wide and flat: the total stands between the two
        boolean third = !total && in.width() >= 250;
        float col = (in.width() - GAP * (third ? 2 : 1)) / (third ? 3 : 2);
        counter(left, true, new RectF(in.left, top, in.left + col, bottom));
        counter(right, false, new RectF(in.right - col, top, in.right, bottom));
        if (third) {
            RectF m = new RectF(in.left + col + GAP, top, in.right - col - GAP, bottom);
            panel(m, color[INK], 18);
            numberWithWord(left + right, words.optString("curves"), m, color[BG], color[BG]);
        }
    }

    private void last(JSONObject s, RectF r) {
        canvas.drawColor(clear ? alpha(color[SURFACE], 0.62f) : color[SURFACE]);
        RectF in = inset(r, r.height() < 90 ? 10 : 14);
        JSONArray shape = s.optJSONArray("shape");
        boolean road = extra && shape != null && shape.length() > 1;
        if (in.width() < 80) {
            column(s, r, false);
            return;
        }
        float titleH = 22 * text, metaH = 18 * text;
        if (in.height() < 60) road = false;
        if (road && in.width() >= 210 && in.height() < 190) { // map beside the text
            float side = Math.min(in.width() * 0.42f, Math.max(in.height(), 70) * 1.15f);
            map(s, new RectF(in.right - side, in.top, in.right, in.bottom));
            in.right -= side + 12;
            road = false;
        }
        String title = s.optString("title"), sub = s.optString("sub");
        float most = Math.min(Math.max(titleH, in.height() * 0.45f), in.height() - 20); // the numbers need the rest
        float wants = wants(title, in.width(), titleH, most, 17 * text, 800);
        if (wants == 0) { // a very long name in a small widget: the date instead
            title = sub;
            sub = "";
            wants = wants(title, in.width(), titleH, most, 17 * text, 800);
        }
        titleH = wants;
        if (titleH > 0) text(title, in.left, in.top, in.width(), titleH, 17 * text, 800, color[INK], -1);
        float top = in.top + titleH;
        metaH = wants(sub, in.width(), metaH, in.height() - titleH - 40, 13.5f * text, 400);
        if (metaH > 0 && in.height() >= titleH + metaH + 30) {
            text(sub, in.left, top, in.width(), metaH, 13.5f * text, 400, color[MUTED], -1);
            top += metaH;
        }
        float rowH = Math.min(44 * text, in.bottom - top);
        if (road && in.bottom - top - rowH >= 50) {
            map(s, new RectF(in.left, top + 8, in.right, in.bottom - rowH - 4));
            top = in.bottom - rowH;
        }
        // beside the map and tall: the total gets its own large line
        if (in.bottom - top >= 84 * text) {
            float mid = in.bottom - 32 * text;
            numberWithWord(s.optInt("left") + s.optInt("right"), words.optString("curves"), new RectF(in.left, top, in.right, mid), color[INK], color[MUTED]);
            leftRight(s, new RectF(in.left, mid, in.right, in.bottom), false, color[LEFT], color[INK], color[RIGHT]);
        } else {
            leftRight(s, new RectF(in.left, top, in.right, in.bottom), in.width() >= 130, color[LEFT], color[INK], color[RIGHT]);
        }
    }

    private void all(JSONObject s, RectF r) {
        page(r);
        RectF in = inset(r, r.height() < 90 || r.width() < 110 ? 8 : 14);
        int total = s.optInt("left") + s.optInt("right");
        boolean small = in.width() < 130 || in.height() < 70;
        if (scenery && !small) {
            float sun = Math.max(11, Math.min(24, r.height() * 0.1f));
            canvas.drawCircle(in.right - sun, in.top + sun, sun, fill(color[SUN]));
        }
        if (small) {
            if (in.width() < 100) column(s, r, false);
            else if (in.width() >= 200) leftRight(s, in, true, color[LEFT], color[INK], color[RIGHT]);
            else numberWithWord(total, words.optString("curves"), in, color[INK], color[MUTED]);
            return;
        }
        float titleH = 22 * text, rowH = 34 * text, metaH = 18 * text;
        titleH = Math.max(titleH, wants(s.optString("title"), in.width(), titleH, Math.max(titleH, in.height() * 0.3f), 17 * text, 800));
        text(s.optString("title"), in.left, in.top, in.width(), titleH, 17 * text, 800, color[INK], -1);
        float top = in.top + titleH;
        float bottom = in.bottom;
        if (in.height() >= 100) {
            metaH = Math.max(metaH, wants(s.optString("sub"), in.width(), metaH, Math.max(metaH, in.height() * 0.25f), 13.5f * text, 700));
            text(s.optString("sub"), in.left, bottom - metaH, in.width(), metaH, 13.5f * text, 700, color[INK], -1);
            bottom -= metaH + 2;
        }
        if (bottom - top < 40 + rowH) {
            leftRight(s, new RectF(in.left, top, in.right, bottom), true, color[LEFT], color[INK], color[RIGHT]);
            return;
        }
        // tall: between the title and the mountains, not in the middle of them
        float free = bottom - rowH - top;
        float numH = Math.min(free, Math.max(150, free * 0.75f));
        numberWithWord(total, words.optString("curves"), new RectF(in.left, top, in.right, top + numH), color[INK], color[MUTED]);
        leftRight(s, new RectF(in.left, bottom - rowH, in.right, bottom), false, color[LEFT], color[INK], color[RIGHT]);
    }

    // -------------------------------------------------------------------------------------------
    // the app's building blocks

    /** Page background with mountains (Scenery.tsx). */
    private void page(RectF r) {
        canvas.drawColor(clear ? alpha(color[BG], 0.62f) : color[BG]);
        if (!scenery) return;
        canvas.save();
        float k = Math.max(r.width() / 400, Math.min(r.height(), 260) * 0.55f / 110);
        canvas.translate(r.right - 400 * k, r.bottom - 160 * k);
        canvas.scale(k, k);
        canvas.drawPath(PathParser.createPathFromPathData(HILLS_FAR), fill(color[FAR]));
        canvas.drawPath(PathParser.createPathFromPathData(SNOW), fill(alpha(color[SURFACE], 0.55f)));
        canvas.drawPath(PathParser.createPathFromPathData(HILLS_MID), fill(color[MID]));
        canvas.drawPath(PathParser.createPathFromPathData(ROAD), stroke(color[FAR], 7));
        Paint dash = stroke(alpha(BRAND, 0.5f), 1.4f);
        dash.setPathEffect(new android.graphics.DashPathEffect(new float[] {6, 6}, 0));
        canvas.drawPath(PathParser.createPathFromPathData(ROAD), dash);
        canvas.drawPath(PathParser.createPathFromPathData(HILLS_NEAR), fill(color[NEAR]));
        canvas.restore();
    }

    /** A thin line so a dark widget doesn't melt into a dark wallpaper. */
    private void edge(Path card) {
        canvas.drawPath(card, stroke(alpha(color[LINE], 0.9f), 2));
    }

    private void status(JSONObject s, RectF r) {
        shadowPanel(r, color[SURFACE], 14);
        String state = s.optString("dot");
        float d = 6;
        canvas.drawCircle(r.left + 12 + d, r.centerY(), d, fill("go".equals(state) ? color[GO] : "ready".equals(state) ? SIGNAL : color[MUTED]));
        float x = r.left + 12 + 2 * d + 8;
        text(s.optString("title"), x, r.top + 5, r.right - 8 - x, r.height() - 10, 15 * text, 700, color[INK], -1);
    }

    private void counter(int n, boolean left, RectF r) {
        int main = color[left ? LEFT : RIGHT];
        shadowPanel(r, color[left ? LEFT_SOFT : RIGHT_SOFT], 18);
        RectF line = inset(r, 1.25f);
        canvas.drawRoundRect(line, 17, 17, stroke(main, 2.5f));
        String word = words.optString(left ? "left" : "right").toUpperCase(java.util.Locale.ROOT);
        String num = String.valueOf(n);
        RectF in = inset(r, r.width() < 60 ? 4 : 8);
        // both sides show their word, or both only the arrow
        float inline = in.width() - 18 * text - 4;
        boolean tall = in.height() >= 118;
        boolean named = true;
        for (String side : new String[] {"left", "right"}) named &= fitted(words.optString(side).toUpperCase(java.util.Locale.ROOT), tall ? in.width() : inline, 20 * text, 14 * text, 800, 0) != null;
        if (tall) { // arrow, number, word: like the ride screen
            float icon = Math.min(46, in.height() * 0.25f);
            float wordH = named ? 20 * text : 0;
            float numH = Math.min(96, in.height() - icon - wordH);
            float y = in.centerY() - (icon + numH + wordH) / 2;
            icon(left ? ARROW_LEFT : ARROW_RIGHT, in.centerX() - icon / 2, y, icon, main, 2.8f);
            text(num, in.left, y + icon, in.width(), numH, 96, 800, main, 0);
            if (named) text(word, in.left, y + icon + numH, in.width(), wordH, 16 * text, 800, main, 0);
        } else if (in.height() >= 56) { // number, below it arrow and word
            float wordH = 20 * text;
            text(num, in.left, in.top, in.width(), in.height() - wordH, 80, 800, main, 0);
            float ic = 18 * text;
            float ww = Math.min(width(word, 14 * text, 800) + 1, inline);
            if (!named) { // no room for the word: the arrow says it
                icon(left ? ARROW_LEFT : ARROW_RIGHT, in.centerX() - ic / 2, in.bottom - wordH + (wordH - ic) / 2, ic, main, 2.8f);
                return;
            }
            float x = in.centerX() - (ww + ic + 4) / 2;
            float y = in.bottom - wordH;
            icon(left ? ARROW_LEFT : ARROW_RIGHT, left ? x : x + ww + 4, y + (wordH - ic) / 2, ic, main, 2.8f);
            text(word, left ? x + ic + 4 : x, y, ww, wordH, 14 * text, 800, main, 0);
        } else { // flat: arrow beside the number
            float ic = Math.min(Math.min(26, in.height() * 0.75f), in.width() * 0.4f);
            icon(left ? ARROW_LEFT : ARROW_RIGHT, left ? in.left : in.right - ic, in.centerY() - ic / 2, ic, main, 2.8f);
            text(num, left ? in.left + ic : in.left, in.top, in.width() - ic, in.height(), 60, 800, main, 0);
        }
    }

    /**
     * One cell wide: left, total and right below each other, over the full width and all numbers in
     * one size. Too low for that: the total alone. bands = in the colours of the counters.
     */
    private void column(JSONObject s, RectF r, boolean bands) {
        int left = s.optInt("left"), right = s.optInt("right");
        String word = words.optString("curves");
        if (r.height() < 96) {
            if (bands) canvas.drawColor(color[INK]);
            numberWithWord(left + right, word, inset(r, 5), color[bands ? BG : INK], color[bands ? BG : MUTED]);
            return;
        }
        // without bands the three stay together in the middle of a tall widget
        float third = bands ? r.height() / 3 : Math.min(r.height() / 3, 84 * text);
        float top = r.centerY() - third * 1.5f;
        float w = r.width() - 14;
        boolean above = third >= 44; // arrow or word above or below the number, else beside it
        float small = above ? Math.min(third * 0.3f, 26) : Math.min(third * 0.5f, 14);
        String[] numbers = {String.valueOf(left), String.valueOf(left + right), String.valueOf(right)};
        float size = 44;
        for (int i = 0; i < 3; i++) size = Math.min(size, fit(numbers[i], above || i == 1 ? w : w - small, above ? third - small - 8 : third - 4, 44, 800));
        float wordH = Math.min(small, 16 * text);
        for (int i = 0; i < 3; i++) {
            RectF b = new RectF(r.left, top + i * third, r.right, top + (i + 1) * third);
            int ink = i == 1 ? color[bands ? BG : INK] : color[i == 0 ? LEFT : RIGHT];
            if (bands) canvas.drawRect(b, fill(color[i == 0 ? LEFT_SOFT : i == 1 ? INK : RIGHT_SOFT]));
            String arrow = i == 0 ? ARROW_LEFT : ARROW_RIGHT;
            float x = b.left + 7;
            if (i == 1) {
                Fitted f = above ? fitted(word, w, wordH * 1.1f, 14 * text, 700, 0) : null;
                float extra = f == null ? 0 : wordH;
                float y = b.centerY() - (size + extra) / 2;
                text(numbers[i], x, y, w, size * 1.05f, size, 800, ink, 0);
                if (f != null) text(word, x, y + size, w, wordH * 1.1f, 14 * text, 700, bands ? ink : color[MUTED], 0);
            } else if (above) {
                float y = b.centerY() - (small + size) / 2;
                icon(arrow, b.centerX() - small / 2, y, small, ink, 2.8f);
                text(numbers[i], x, y + small, w, size * 1.05f, size, 800, ink, 0);
            } else {
                float all = small + width(numbers[i], size, 800);
                float from = b.centerX() - all / 2;
                icon(arrow, i == 0 ? from : from + all - small, b.centerY() - small / 2, small, ink, 2.8f);
                text(numbers[i], i == 0 ? from + small : from, b.top, all - small + 0.5f, third, size, 800, ink, 0);
            }
        }
    }

    private void totalBar(int n, RectF r) {
        shadowPanel(r, color[INK], 18);
        String num = String.valueOf(n);
        float size = 32 * text;
        float nw = Math.min(width(num, size, 800) + 2, r.width() * 0.5f);
        if (fitted(words.optString("total"), r.width() - 40 - nw, r.height() - 6, 15 * text, 700, 0) == null) { // too narrow for the words
            text(num, r.left + 8, r.top, r.width() - 16, r.height(), size, 800, color[BG], 0);
            return;
        }
        text(num, r.right - 16 - nw, r.top, nw, r.height(), size, 800, color[BG], 1);
        text(words.optString("total"), r.left + 16, r.top + 3, r.width() - 40 - nw, r.height() - 6, 15 * text, 700, color[BG], -1);
    }

    private void tile(String label, String value, RectF r) {
        shadowPanel(r, color[SURFACE], 16);
        float half = r.height() * 0.42f;
        text(label.toUpperCase(java.util.Locale.ROOT), r.left + 8, r.top + 4, r.width() - 16, half - 4, 11.5f * text, 700, color[MUTED], 0);
        text(value, r.left + 8, r.top + half, r.width() - 16, r.height() - half - 4, 19 * text, 800, color[INK], 0);
    }

    private void startButton(JSONObject s, RectF r) {
        String look = s.optString("look", "go");
        boolean ready = "ready".equals(look);
        shadowPanel(r, ready ? SIGNAL : color["stop".equals(look) ? STOP : GO], Math.min(26, r.height() * 0.3f));
        String label = s.optString("button", c.getString(R.string.w_start));
        int ink = ready ? SIGNAL_INK : 0xFFFFFFFF;
        RectF in = new RectF(r.left + 8, r.top + 4, r.right - 8, r.bottom - 4);
        button(r, s.optString("action", "start"));
        if (in.width() < 72) { // one cell: a play or stop sign
            float d = Math.min(Math.min(in.width(), in.height()) * 0.3f, 22);
            if ("go".equals(look)) icon("M8 5v14l11-7z", in.centerX() - d * 1.2f, in.centerY() - d * 1.2f, d * 2.4f, ink);
            else canvas.drawRoundRect(new RectF(in.centerX() - d * 0.75f, in.centerY() - d * 0.75f, in.centerX() + d * 0.75f, in.centerY() + d * 0.75f), 4, 4, fill(ink));
            return;
        }
        text(label, in.left, in.top, in.width(), in.height(), 26 * text, 800, ink, 0);
    }

    private void ridesButton(JSONObject s, RectF r) {
        shadowPanel(r, color[SOFT], Math.min(20, r.height() * 0.3f));
        String label = s.optString("rides", c.getString(R.string.w_rides));
        if (r.width() > r.height() * 2) { // icon beside the word
            float ww = Math.min(width(label, 17 * text, 800), r.width() - 60);
            float x = r.centerX() - (ww + 32) / 2;
            icon(LIST, x, r.centerY() - 12, 24, color[INK], 2.4f);
            text(label, x + 32, r.top, ww + 1, r.height(), 17 * text, 800, color[INK], -1);
        } else {
            float ic = Math.min(28, r.height() * 0.4f);
            float wordH = Math.min(18 * text, r.height() * 0.36f);
            float y = r.centerY() - (ic + wordH + 2) / 2;
            icon(LIST, r.centerX() - ic / 2, y, ic, color[INK], 2.4f);
            text(label, r.left + 4, y + ic + 2, r.width() - 8, wordH, 13.5f * text, 800, color[INK], 0);
        }
        button(r, "rides");
    }

    private void button(RectF r, String action) {
        result.places.add(new RectF(r));
        result.actions.add(action);
    }

    /** "24 Kurven": large number, small word behind it (or below it when narrow). */
    private void numberWithWord(int n, String word, RectF r, int ink, int wordInk) {
        String num = String.valueOf(n);
        RectF in = inset(r, r.width() < 60 ? 1 : 4);
        if (in.width() < 120 && in.height() >= 44) {
            float wordH = Math.min(18 * text, in.height() * 0.34f);
            float numH = Math.min(fit(num, in.width(), in.height() - wordH, 64, 800) * 1.05f, in.height() - wordH);
            float y = in.centerY() - (numH + wordH) / 2;
            text(num, in.left, y, in.width(), numH, 64, 800, ink, 0);
            text(word, in.left, y + numH, in.width(), wordH, 14 * text, 700, wordInk, 0);
            return;
        }
        float ws = Math.max(11, Math.min(18 * text, in.height() * 0.4f));
        float size = fit(num, Math.max(in.width() * 0.5f, in.width() - width(word, ws, 700) - 8), in.height(), 84, 800);
        float nw = width(num, size, 800);
        float ww = width(word, ws, 700);
        if (nw + 6 + ww > in.width() + 1) { // the number alone
            text(num, in.left, in.top, in.width(), in.height(), 84, 800, ink, 0);
            return;
        }
        float x = in.centerX() - (nw + 6 + ww) / 2;
        text(num, x, in.top, nw + 1, in.height(), size, 800, ink, -1);
        // both words stand on the same line
        TextPaint p = paint(ws, 700, wordInk);
        TextPaint big = paint(size, 800, ink);
        float base = in.centerY() - (big.ascent() + big.descent()) / 2;
        canvas.drawText(word, x + nw + 6, base, p);
    }

    /** "↰ 16 · 24 · 8 ↱" (.lr-row) */
    private void leftRight(JSONObject s, RectF r, boolean total, int l, int m, int rr) {
        String a = String.valueOf(s.optInt("left"));
        String b = String.valueOf(s.optInt("right"));
        String sum = String.valueOf(s.optInt("left") + s.optInt("right"));
        float ic = Math.min(Math.min(28 * text, r.height() * 0.8f), r.width() * 0.19f);
        String widest = a.length() > b.length() ? a : b;
        if (total && sum.length() > widest.length()) widest = sum;
        float room = r.width() - 2 * ic - (total ? 24 : 16);
        float size = fit(widest, room / (total ? 3 : 2), r.height(), 30 * text, 800);
        if (size < 13 && r.height() > 20) { // the numbers matter most: smaller arrows, no total
            total = false;
            ic = Math.min(ic, r.width() * 0.13f);
            room = r.width() - 2 * ic - 16;
            size = fit(widest, room / 2, r.height(), 30 * text, 800);
        }
        icon(ARROW_LEFT, r.left - ic * 0.12f, r.centerY() - ic / 2, ic, l, 2.6f);
        text(a, r.left + ic, r.top, room / 2, r.height(), size, 800, l, -1);
        if (total) text(sum, r.left, r.top, r.width(), r.height(), size, 800, m, 0);
        text(b, r.right - ic - room / 2, r.top, room / 2, r.height(), size, 800, rr, 1);
        icon(ARROW_RIGHT, r.right - ic * 0.88f, r.centerY() - ic / 2, ic, rr, 2.6f);
    }

    /** The road on a grid with a dot per curve, like the pictures in the list of rides. */
    private void map(JSONObject s, RectF r) {
        canvas.save();
        Path box = new Path();
        box.addRoundRect(r, 16, 16, Path.Direction.CW);
        canvas.clipPath(box);
        canvas.drawColor(color[SOFT]);
        Paint grid = stroke(color[LINE], 1);
        for (float x = r.left + 24; x < r.right; x += 24) canvas.drawLine(x, r.top, x, r.bottom, grid);
        for (float y = r.top + 24; y < r.bottom; y += 24) canvas.drawLine(r.left, y, r.right, y, grid);

        JSONArray shape = s.optJSONArray("shape");
        int n = shape == null ? 0 : shape.length();
        if (n > 1) {
            double k = Math.cos(Math.toRadians(shape.optJSONArray(0).optDouble(0, 0)));
            double minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9;
            for (int i = 0; i < n; i++) {
                double x = shape.optJSONArray(i).optDouble(1, 0) * k;
                double y = -shape.optJSONArray(i).optDouble(0, 0);
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
            double zoom = Math.min((r.width() - 28) / Math.max(1e-6, maxX - minX), (r.height() - 28) / Math.max(1e-6, maxY - minY));
            double ox = r.centerX() - (minX + maxX) / 2 * zoom;
            double oy = r.centerY() - (minY + maxY) / 2 * zoom;
            Path road = new Path();
            float[] first = null, end = null;
            for (int i = 0; i < n; i++) {
                float[] p = place(shape.optJSONArray(i), k, zoom, ox, oy);
                if (first == null) road.moveTo(p[0], p[1]);
                else road.lineTo(p[0], p[1]);
                if (first == null) first = p;
                end = p;
            }
            canvas.drawPath(road, stroke(alpha(color[INK], 0.35f), 6.5f));
            canvas.drawPath(road, stroke(BRAND, 4.5f));
            JSONArray dots = s.optJSONArray("dots");
            for (int i = 0; dots != null && i < dots.length(); i++) {
                JSONArray d = dots.optJSONArray(i);
                float[] p = place(d, k, zoom, ox, oy);
                canvas.drawCircle(p[0], p[1], 3, fill(color[d.optInt(2) < 0 ? LEFT : RIGHT]));
            }
            for (int i = 0; i < 2; i++) {
                float[] p = i == 0 ? end : first;
                canvas.drawCircle(p[0], p[1], 6, fill(color[SURFACE]));
                canvas.drawCircle(p[0], p[1], 4.5f, fill(color[i == 0 ? STOP : GO]));
            }
        }
        canvas.restore();
    }

    private static float[] place(JSONArray p, double k, double zoom, double ox, double oy) {
        return new float[] {(float) (p.optDouble(1, 0) * k * zoom + ox), (float) (-p.optDouble(0, 0) * zoom + oy)};
    }

    // -------------------------------------------------------------------------------------------
    // drawing helpers

    private static RectF inset(RectF r, float by) {
        return new RectF(r.left + by, r.top + by, r.right - by, r.bottom - by);
    }

    private static int alpha(int color, float a) {
        return Color.argb(Math.round(255 * a), Color.red(color), Color.green(color), Color.blue(color));
    }

    private static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    private static Paint stroke(int color, float width) {
        Paint p = fill(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    private void panel(RectF r, int fill, float radius) {
        canvas.drawRoundRect(r, radius, radius, fill(fill));
    }

    private void shadowPanel(RectF r, int fill, float radius) {
        Paint p = fill(fill);
        p.setShadowLayer(6, 0, 2, 0x1F14140A);
        canvas.drawRoundRect(r, radius, radius, p);
    }

    /** 24 × 24 filled icon */
    private void icon(String path, float x, float y, float size, int color) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(size / 24, size / 24);
        canvas.drawPath(PathParser.createPathFromPathData(path), fill(color));
        canvas.restore();
    }

    /** 24 × 24 line icon */
    private void icon(String path, float x, float y, float size, int color, float width) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(size / 24, size / 24);
        canvas.drawPath(PathParser.createPathFromPathData(path), stroke(color, width));
        canvas.restore();
    }

    private TextPaint paint(float size, int weight, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setColor(color);
        p.setTextSize(size);
        Typeface face = null;
        try {
            face = ResourcesCompat.getFont(c, weight == 800 ? R.font.atkinson_800 : weight == 700 ? R.font.atkinson_700 : R.font.atkinson_400);
        } catch (RuntimeException ignored) {
            // the phone's own font is still readable
        }
        p.setTypeface(face != null ? face : weight >= 700 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        return p;
    }

    private float width(String s, float size, int weight) {
        return paint(size, weight, 0).measureText(s);
    }

    /** The largest size (at most `max`) at which a number fits the box. */
    private float fit(String s, float w, float h, float max, int weight) {
        TextPaint p = paint(Math.min(max, h / 1.05f), weight, 0);
        while (p.getTextSize() > 4 && p.measureText(s) > w) p.setTextSize(p.getTextSize() - 0.25f);
        return p.getTextSize();
    }

    /** Text in the size and lines that fit its box */
    private static final class Fitted {
        TextPaint paint;
        List<String> lines;

        float height() {
            return lines.size() * paint.getTextSize() * SPACING;
        }
    }

    private static final float SPACING = 1.15f;
    /** smaller can't be read */
    private static final float MIN_TEXT = 9;

    /**
     * Never cuts: words get a bit smaller, then go on the next line, then get smaller still.
     * Null when that isn't enough; the caller then shows something shorter or nothing.
     */
    private Fitted fitted(String s, float w, float h, float max, int weight, int color) {
        if (s.isEmpty()) return null;
        // "10,4 km" stays together
        String[] words = s.replaceAll("(\\d) (?=(h|km|mi)\\b)", "$1\u00a0").split("(?<=[ -])");
        Fitted f = new Fitted();
        f.paint = paint(max, weight, color);
        for (float size = max; size >= MIN_TEXT; size -= 0.25f) {
            f.paint.setTextSize(size);
            f.lines = wrap(words, f.paint, w);
            if (f.lines == null || (f.lines.size() > 1 ? f.height() : size * 1.05f) > h) continue;
            if (f.lines.size() > 1) { // rather one line when it is nearly as large
                float one = fit(s, w, h, max, weight);
                if (one >= max * 0.75f && one >= MIN_TEXT) {
                    f.paint.setTextSize(one);
                    f.lines = java.util.Collections.singletonList(s);
                }
            }
            return f;
        }
        return null;
    }

    /** Null when a single word is wider than the box. */
    private static List<String> wrap(String[] words, TextPaint p, float w) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : words) {
            if (p.measureText(word.trim()) > w) return null;
            if (!line.isEmpty() && p.measureText((line + word).trim()) > w) {
                lines.add(line.replaceAll("[ ·]+$", ""));
                line = "";
            }
            if (!line.isEmpty() || !word.trim().equals("·")) line += word; // no line starts with the dot
        }
        lines.add(line.trim());
        return lines;
    }

    /** Text in a box, centred up and down. align: -1 left, 0 middle, 1 right. */
    private void text(String s, float x, float y, float w, float h, float size, int weight, int color, int align) {
        Fitted f = fitted(s, w, h, size, weight, color);
        if (f == null) {
            if (s.isEmpty()) return;
            if (!s.matches("\\d+")) {
                result.leftOut.add(s);
                return;
            }
            f = new Fitted(); // a count is always shown, however small
            f.paint = paint(fit(s, w, h, size, weight), weight, color);
            f.lines = java.util.Collections.singletonList(s);
        }
        float step = f.paint.getTextSize() * SPACING;
        float base = y + h / 2 - (f.paint.ascent() + f.paint.descent()) / 2 - step * (f.lines.size() - 1) / 2;
        for (String line : f.lines) {
            float lw = f.paint.measureText(line);
            canvas.drawText(line, align < 0 ? x : align > 0 ? x + w - lw : x + (w - lw) / 2, base, f.paint);
            base += step;
        }
    }

    /** Height a text wants: one line, or more when it has to wrap and may. 0 = doesn't fit. */
    private float wants(String s, float w, float line, float most, float size, int weight) {
        Fitted f = fitted(s, w, most, size, weight, 0);
        return f == null ? 0 : Math.min(most, f.lines.size() == 1 ? line : Math.max(line, f.height() + 3));
    }
}
