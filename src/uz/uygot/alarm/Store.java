package uz.uygot.alarm;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Signallarni saqlash (SharedPreferences ichida JSON ko'rinishida). */
public final class Store {

    private static final String PREFS = "uygot";
    private static final String KEY_ALARMS = "alarms";
    private static final String KEY_NEXT_ID = "nextId";

    private Store() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static List<Alarm> load(Context ctx) {
        List<Alarm> out = new ArrayList<Alarm>();
        String raw = prefs(ctx).getString(KEY_ALARMS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) {
                    out.add(Alarm.fromJson(o));
                }
            }
        } catch (JSONException e) {
            out.clear();
        }
        sort(out);
        return out;
    }

    public static void save(Context ctx, List<Alarm> list) {
        JSONArray arr = new JSONArray();
        for (int i = 0; i < list.size(); i++) {
            try {
                arr.put(list.get(i).toJson());
            } catch (JSONException ignored) {
                // bitta yozuv buzilsa, qolganlari saqlanaveradi
            }
        }
        prefs(ctx).edit().putString(KEY_ALARMS, arr.toString()).apply();
    }

    public static Alarm byId(Context ctx, int id) {
        List<Alarm> list = load(ctx);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == id) {
                return list.get(i);
            }
        }
        return null;
    }

    /** Signalni qo'shadi yoki mavjudini almashtiradi. */
    public static void put(Context ctx, Alarm a) {
        List<Alarm> list = load(ctx);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == a.id) {
                list.set(i, a);
                found = true;
                break;
            }
        }
        if (!found) {
            list.add(a);
        }
        save(ctx, list);
    }

    public static void delete(Context ctx, Alarm a) {
        List<Alarm> list = load(ctx);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id == a.id) {
                list.remove(i);
            }
        }
        save(ctx, list);
        // vazifalarning namuna fayllarini ham tozalaymiz
        for (int i = 0; i < a.missions.size(); i++) {
            File f = a.missions.get(i).refFile(ctx);
            if (f.isFile()) {
                f.delete();
            }
        }
    }

    public static int nextId(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int id = p.getInt(KEY_NEXT_ID, 1);
        p.edit().putInt(KEY_NEXT_ID, id + 1).apply();
        return id;
    }

    public static void sort(List<Alarm> list) {
        Collections.sort(list, new Comparator<Alarm>() {
            @Override
            public int compare(Alarm a, Alarm b) {
                int am = a.hour * 60 + a.minute;
                int bm = b.hour * 60 + b.minute;
                if (am != bm) {
                    return am < bm ? -1 : 1;
                }
                return a.id - b.id;
            }
        });
    }
}
