package com.korbi.simplecurvecounter.tracking;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.util.Base64;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;

/** Web ↔ native bridge for the home screen widgets. Contract: src/widgets.ts. */
@CapacitorPlugin(name = "Widgets")
public class WidgetsPlugin extends Plugin {
    /** the widget button that opened the app, until the web layer takes it (also after a cold start) */
    private static String pending;
    private static WidgetsPlugin instance;

    @Override
    public void load() {
        instance = this;
    }

    /** Called by MainActivity for the launch intent and every new intent. */
    public static synchronized void handle(Intent intent) {
        String a = intent == null ? null : intent.getAction();
        if (AppWidgetManager.ACTION_APPWIDGET_CONFIGURE.equals(a)) { // the pencil on the home screen (Android 12+)
            pending = "edit " + intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        } else if (a != null && a.startsWith(RideWidget.ACTION)) {
            pending = a.substring(RideWidget.ACTION.length());
        } else {
            return;
        }
        if (instance != null) instance.notifyListeners("action", new JSObject());
    }

    private static synchronized String takePending() {
        String a = pending;
        pending = null;
        return a;
    }

    @PluginMethod
    public void take(PluginCall call) {
        JSObject r = new JSObject();
        r.put("action", takePending());
        call.resolve(r);
    }

    @PluginMethod
    public void set(PluginCall call) {
        RideWidget.save(getContext(), call.getString("state", "{}"));
        call.resolve();
    }

    @PluginMethod
    public void list(PluginCall call) {
        try {
            JSObject r = new JSObject();
            r.put("widgets", RideWidget.list(getContext()));
            call.resolve(r);
        } catch (JSONException e) {
            call.reject("could not list widgets", e);
        }
    }

    @PluginMethod
    public void options(PluginCall call) {
        RideWidget.setOptions(getContext(), call.getInt("id", 0), call.getObject("options", new JSObject()).toString());
        call.resolve();
    }

    /** The widget as a picture, drawn by the same code as on the home screen. */
    @PluginMethod
    public void preview(PluginCall call) {
        float w = Math.max(40, Math.min(600, call.getFloat("w", 300f)));
        float h = Math.max(40, Math.min(900, call.getFloat("h", 150f)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        RideWidget.preview(getContext(), call.getString("kind", "Start"), call.getObject("options", new JSObject()), w, h).compress(Bitmap.CompressFormat.PNG, 100, out);
        JSObject r = new JSObject();
        r.put("url", "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP));
        call.resolve(r);
    }

    @PluginMethod
    public void pin(PluginCall call) {
        boolean asked = false;
        AppWidgetManager m = AppWidgetManager.getInstance(getContext());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && m != null && m.isRequestPinAppWidgetSupported()) {
            for (Class<?> k : RideWidget.KINDS) {
                if (k.getSimpleName().equals(call.getString("kind"))) asked = m.requestPinAppWidget(new ComponentName(getContext(), k), null, null);
            }
        }
        JSObject r = new JSObject();
        r.put("asked", asked);
        call.resolve(r);
    }
}
