package com.korbi.simplecurvecounter.tracking;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.RectF;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Draws every widget in every size: must not crash, every button must lie inside the widget, and no
 * text may be missing where there is room.
 * With a files/widget-state.json (output of widgetState() in src/widgets.ts) it uses that state
 * and leaves the pictures in files/widgets/.
 */
@RunWith(AndroidJUnit4.class)
public class RideWidgetTest {
    private static final int[] WIDTHS = {60, 130, 200, 280, 370};
    private static final int[] HEIGHTS = {60, 100, 160, 220, 340, 450};

    /** The largest text setting, large numbers and a name as long as the app allows (60 letters). */
    private static final String HARD = "{look:{textScale:1.3},words:{left:'Links',right:'Rechts',curves:'Kurven',total:'Kurven gesamt',time:'Fahrzeit',distance:'Strecke'},"
        + "Start:{button:'Fahrt starten',rides:'Fahrten',status:{title:'Gerade keine Fahrt'}},"
        + "Ride:{title:'Tippen zum Aktualisieren',left:1234,right:987,time:'12:47 h',distance:'1.238,4 km'},"
        + "Last:{title:'Große Alpenrunde mit Karl und Sabine über das Stilfser Joch',sub:'Mo., 21. Dez. 2026 · 1.238,4 km',left:1234,right:987,shape:[[47,11],[47.1,11.1],[47,11.2]]},"
        + "All:{title:'Meine Kurven 2026',sub:'123 Fahrten · 12.346,1 km',left:12345,right:9876}}";

    @Test
    public void nothingCutWithLongTexts() throws Exception {
        draw(new JSONObject(HARD), "hard-");
    }

    @Test
    public void everySize() throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File in = new File(c.getFilesDir(), "widget-state.json");
        JSONObject state = new JSONObject();
        if (in.exists()) {
            byte[] b = new byte[(int) in.length()];
            try (FileInputStream s = new FileInputStream(in)) {
                assertEquals(b.length, s.read(b));
            }
            state = new JSONObject(new String(b, StandardCharsets.UTF_8));
        }
        draw(state, "");
    }

    private static void draw(JSONObject state, String prefix) throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        boolean keep = new File(c.getFilesDir(), "widget-state.json").exists();
        File out = new File(c.getFilesDir(), "widgets");
        out.mkdirs();
        for (Class<?> k : RideWidget.KINDS) {
            for (int w : WIDTHS) {
                for (int h : HEIGHTS) {
                    for (boolean dark : new boolean[] {false, true}) {
                        WidgetArt.Result r = WidgetArt.draw(c, k.getSimpleName(), state, dark, w, h, 1.5f);
                        assertEquals(Math.round(w * 1.5f), r.bitmap.getWidth());
                        assertTrue(r.places.size() <= 2);
                        for (RectF p : r.places) assertTrue(k + " " + w + "x" + h, p.width() >= 40 && p.height() >= 40 && new RectF(0, 0, w, h).contains(p));
                        // nothing is ever cut; from two cells on, nothing is left out either (long names wrap)
                        if (w >= 200 && h >= 100) assertEquals(k + " " + w + "x" + h, "[]", r.leftOut.toString());
                        if (!keep) continue;
                        try (FileOutputStream o = new FileOutputStream(new File(out, prefix + k.getSimpleName() + "-" + (dark ? "dark" : "light") + "-" + w + "x" + h + ".png"))) {
                            r.bitmap.compress(Bitmap.CompressFormat.PNG, 100, o);
                        }
                    }
                }
            }
        }
    }
}
