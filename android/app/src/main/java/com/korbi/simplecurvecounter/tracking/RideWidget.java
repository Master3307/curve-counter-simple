package com.korbi.simplecurvecounter.tracking;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;
import android.widget.RemoteViews;

import com.korbi.simplecurvecounter.MainActivity;
import com.korbi.simplecurvecounter.R;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The four home screen widgets. The app writes finished texts and numbers (src/widgets.ts); they
 * are kept here so the widgets also work while the app is closed. WidgetArt draws them. Every
 * button opens the app: Android only lets a visible app start GPS recording, and stopping asks first.
 */
public abstract class RideWidget extends AppWidgetProvider {
    public static final class Start extends RideWidget {}

    public static final class Ride extends RideWidget {}

    public static final class Last extends RideWidget {}

    public static final class All extends RideWidget {}

    static final Class<?>[] KINDS = {Start.class, Ride.class, Last.class, All.class};
    static final String ACTION = "com.korbi.simplecurvecounter.widget.";
    private static final String TAG = "RideWidget";
    /** the app reports at least every 30 s (a sleeping app: once a minute) */
    private static final long STALE_MS = 150_000;
    private static final int[] ZONES = {R.id.w_zone1, R.id.w_zone2};
    private static final int[] TAPS = {R.id.w_tap1, R.id.w_tap2};

    /** what each kind shows right now, so unchanged widgets are left alone */
    private static final Map<String, String> shown = new HashMap<>();
    /** when the shown running ride was last reported; MAX = nothing that can get old */
    private static volatile long reportedAt;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("widgets", Context.MODE_PRIVATE);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        update(c, getClass(), true);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, getClass(), true); // new size
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor e = prefs(c).edit();
        for (int id : ids) e.remove("options" + id);
        e.apply();
    }

    // -------------------------------------------------------------------------------------------
    // widget page in the app

    /** The widgets on the home screen: [{id, kind, w, h, options}] */
    static JSONArray list(Context c) throws JSONException {
        JSONArray res = new JSONArray();
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (Class<?> k : KINDS) {
            for (int id : m == null ? new int[0] : m.getAppWidgetIds(new ComponentName(c, k))) {
                float[] size = size(c, k.getSimpleName(), m.getAppWidgetOptions(id));
                res.put(new JSONObject().put("id", id).put("kind", k.getSimpleName()).put("w", size[0]).put("h", size[1]).put("options", options(c, id)));
            }
        }
        return res;
    }

    /** Own settings of one widget; anything missing follows the app. Kept until the widget is removed. */
    static void setOptions(Context c, int id, String options) {
        prefs(c).edit().putString("options" + id, options).apply();
        for (Class<?> k : KINDS) update(c, k, true);
    }

    private static JSONObject options(Context c, int id) {
        return parse(prefs(c).getString("options" + id, "{}"));
    }

    static Bitmap preview(Context c, String kind, JSONObject options, float w, float h) {
        JSONObject state = with(state(c, kind), kind, options);
        String theme = state.optJSONObject("look").optString("theme", "system");
        boolean night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return WidgetArt.draw(c, kind, state, "system".equals(theme) ? night : "dark".equals(theme), w, h, 2.5f).bitmap;
    }

    // -------------------------------------------------------------------------------------------

    private static JSONObject parse(String json) {
        try {
            return new JSONObject(json);
        } catch (JSONException e) {
            Log.w(TAG, "unreadable", e);
            return new JSONObject();
        }
    }

    /** The app's last state; before its first start only the texts that are needed. */
    private static JSONObject state(Context c, String kind) {
        JSONObject all = parse(prefs(c).getString("state", "{}"));
        try {
            if (!all.has(kind)) all.put(kind, new JSONObject().put("title", c.getString(R.string.w_open_app)));
            if (!all.has("words")) all.put("words", defaultWords(c));
        } catch (JSONException e) {
            Log.w(TAG, "state", e);
        }
        return all;
    }

    /** State with one widget's own settings on top of the app's look. */
    private static JSONObject with(JSONObject state, String kind, JSONObject options) {
        JSONObject all = parse(state.toString());
        JSONObject look = all.optJSONObject("look");
        if (look == null) look = new JSONObject();
        try {
            for (Iterator<String> i = options.keys(); i.hasNext(); ) {
                String key = i.next();
                look.put(key, options.get(key));
            }
            all.put("look", look);
            if ("All".equals(kind) && options.optBoolean("year") && all.has("Year")) all.put("All", all.get("Year"));
        } catch (JSONException e) {
            Log.w(TAG, "options", e);
        }
        return all;
    }

    /** New state from the app. */
    static void save(Context c, String state) {
        prefs(c).edit().putString("state", state).apply();
        for (Class<?> k : KINDS) update(c, k, false);
    }

    /** Called with every GPS fix: says so when the app has stopped counting along. */
    static void checkStale(Context c) {
        if (System.currentTimeMillis() - reportedAt > STALE_MS) update(c, Ride.class, true);
    }

    private static synchronized void update(Context c, Class<?> kind, boolean force) {
        String name = kind.getSimpleName();
        JSONObject all = state(c, name);
        JSONObject s = all.optJSONObject(name);
        if (kind == Ride.class) reportedAt = s.has("at") ? s.optLong("at") : Long.MAX_VALUE;
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m == null ? new int[0] : m.getAppWidgetIds(new ComponentName(c, kind));
        if (ids.length == 0) {
            shown.remove(name); // none on the home screen
            return;
        }
        // the large ride widget also has the start button
        String now = String.valueOf(all.opt("look")) + all.opt("words") + s + (kind == Ride.class ? all.opt("Start") : kind == All.class ? all.opt("Year") : "");
        if (!force && now.equals(shown.get(name))) return;
        try {
            if (kind == Ride.class && System.currentTimeMillis() - reportedAt > STALE_MS) {
                s.put("title", s.optString("stale")).put("dot", "off");
                reportedAt = Long.MAX_VALUE; // said once is enough, until the app reports again
            }
        } catch (JSONException e) {
            Log.w(TAG, "state", e);
        }
        for (int id : ids) {
            try {
                m.updateAppWidget(id, views(c, name, with(all, name, options(c, id)), m.getAppWidgetOptions(id)));
            } catch (RuntimeException e) {
                Log.e(TAG, "could not draw " + name, e); // never take the recorder down with it
            }
        }
        shown.put(name, now);
    }

    /** Before the app was opened for the first time. */
    private static JSONObject defaultWords(Context c) throws JSONException {
        return new JSONObject().put("left", c.getString(R.string.w_left)).put("right", c.getString(R.string.w_right))
            .put("curves", c.getString(R.string.w_curves)).put("total", c.getString(R.string.w_curves));
    }

    /** width and height in dp, as the launcher shows it now */
    private static float[] size(Context c, String kind, Bundle size) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        boolean wide = dm.widthPixels > dm.heightPixels;
        float w = size.getInt(wide ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
        float h = size.getInt(wide ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        if (w < 40 || h < 40) { // some launchers say nothing
            w = 250;
            h = "Start".equals(kind) ? 70 : 140;
        }
        return new float[] {w, h};
    }

    private static RemoteViews views(Context c, String kind, JSONObject all, Bundle options) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        float[] size = size(c, kind, options);
        float w = size[0];
        float h = size[1];
        String theme = all.optJSONObject("look").optString("theme", "system");
        // Android refuses pictures larger than 1.5 screens together; two of a third each are safe
        double max = dm.widthPixels * (double) dm.heightPixels / 3;
        float scale = (float) Math.min(dm.density, Math.sqrt(max / (w * h)));

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        // a fixed choice in the app: the same picture in both layouts
        WidgetArt.Result light = WidgetArt.draw(c, kind, all, "dark".equals(theme), w, h, scale);
        WidgetArt.Result dark = "system".equals(theme) ? WidgetArt.draw(c, kind, all, true, w, h, scale) : light;
        v.setImageViewBitmap(R.id.w_light, light.bitmap);
        v.setImageViewBitmap(R.id.w_dark, dark.bitmap);

        for (int i = 0; i < ZONES.length; i++) {
            boolean used = i < light.places.size();
            v.setViewVisibility(ZONES[i], used ? View.VISIBLE : View.GONE);
            if (!used) continue;
            RectF r = light.places.get(i);
            float d = dm.density;
            v.setViewPadding(ZONES[i], Math.round(r.left * d), Math.round(r.top * d), Math.round((w - r.right) * d), Math.round((h - r.bottom) * d));
            String action = light.actions.get(i);
            v.setOnClickPendingIntent(TAPS[i], open(c, action));
            JSONObject b = all.optJSONObject("Start");
            boolean rides = "rides".equals(action);
            v.setContentDescription(TAPS[i], b == null ? c.getString(rides ? R.string.w_rides : R.string.w_start) : b.optString(rides ? "rides" : "button"));
        }
        if (!"Start".equals(kind)) {
            v.setOnClickPendingIntent(android.R.id.background, open(c, "Ride".equals(kind) ? "ride" : "rides"));
            v.setContentDescription(android.R.id.background, spoken(all, kind));
        }
        return v;
    }

    /** One sentence for the screen reader. */
    private static String spoken(JSONObject all, String kind) {
        JSONObject s = all.optJSONObject(kind);
        JSONObject words = all.optJSONObject("words");
        if (s == null || words == null) return "";
        return s.optString("title") + ", " + words.optString("left") + " " + s.optInt("left") + ", " + words.optString("right") + " " + s.optInt("right") + ", "
            + s.optString("Ride".equals(kind) ? "distance" : "sub");
    }

    private static PendingIntent open(Context c, String action) {
        Intent i = new Intent(c, MainActivity.class).setAction(ACTION + action).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
