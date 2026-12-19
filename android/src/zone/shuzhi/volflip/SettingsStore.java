package zone.shuzhi.volflip;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

/** Persistent user settings in the app's private SharedPreferences. */
public final class SettingsStore {
    private static final String PREFS = "volflip_settings";

    private SettingsStore() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String keyMode(Context context) {
        return prefs(context).getString("keyMode", "page");
    }

    public static boolean reverse(Context context) {
        return prefs(context).getBoolean("reverse", false);
    }

    public static boolean haptics(Context context) {
        return prefs(context).getBoolean("haptics", true);
    }

    public static boolean autoConnect(Context context) {
        return prefs(context).getBoolean("autoConnect", true);
    }

    public static boolean developerMode(Context context) {
        return prefs(context).getBoolean("developerMode", false);
    }

    public static String lastAddress(Context context) {
        return prefs(context).getString("lastAddress", "");
    }

    public static String lastName(Context context) {
        return prefs(context).getString("lastName", "");
    }

    public static void rememberHost(Context context, String address, String name) {
        SharedPreferences.Editor editor = prefs(context).edit();
        if (address == null) editor.putString("lastAddress", "");
        else editor.putString("lastAddress", address);
        if (name == null) editor.putString("lastName", "");
        else editor.putString("lastName", name);
        editor.apply();
    }

    public static void forgetHost(Context context) {
        SharedPreferences.Editor editor = prefs(context).edit();
        editor.putString("lastAddress", "");
        editor.putString("lastName", "");
        editor.apply();
        Diagnostics.log("settings", "forgotten host");
    }

    public static JSONObject toJson(Context context) throws JSONException {
        JSONObject out = new JSONObject();
        out.put("keyMode", keyMode(context));
        out.put("reverse", reverse(context));
        out.put("haptics", haptics(context));
        out.put("autoConnect", autoConnect(context));
        out.put("developerMode", developerMode(context));
        out.put("lastAddress", lastAddress(context));
        out.put("lastName", lastName(context));
        return out;
    }

    public static void set(Context context, String key, JSONObject value) throws JSONException {
        if (value == null) return;
        SharedPreferences.Editor editor = prefs(context).edit();
        switch (key) {
            case "keyMode": {
                String next = "arrows".equals(value.optString("value")) ? "arrows" : "page";
                editor.putString("keyMode", next);
                Diagnostics.log("settings", "keyMode=" + next);
                break;
            }
            case "reverse": {
                boolean next = value.optBoolean("value", false);
                editor.putBoolean("reverse", next);
                Diagnostics.log("settings", "reverse=" + next);
                break;
            }
            case "haptics": {
                boolean next = value.optBoolean("value", true);
                editor.putBoolean("haptics", next);
                Diagnostics.log("settings", "haptics=" + next);
                break;
            }
            case "autoConnect": {
                boolean next = value.optBoolean("value", true);
                editor.putBoolean("autoConnect", next);
                Diagnostics.log("settings", "autoConnect=" + next);
                break;
            }
            case "developerMode": {
                boolean next = value.optBoolean("value", false);
                editor.putBoolean("developerMode", next);
                Diagnostics.log("settings", "developerMode=" + next);
                break;
            }
            case "forgetHost": {
                editor.putString("lastAddress", "");
                editor.putString("lastName", "");
                Diagnostics.log("settings", "forgotten host");
                break;
            }
            default:
                throw new IllegalArgumentException("unknown setting: " + key);
        }
        editor.apply();
    }
}
