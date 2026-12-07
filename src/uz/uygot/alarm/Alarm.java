package uz.uygot.alarm;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Bitta signal: vaqt, takrorlanish kunlari va vazifalar zanjiri. */
public class Alarm {

    /** Qattiqlik darajalari uchun mos kelish chegarasi. */
    public static final double[] THRESHOLDS = {0.50, 0.62, 0.74};
    public static final String[] STRICT_NAMES = {"Yumshoq", "O'rtacha", "Qattiq"};

    /** Hafta kunlari — dushanbadan boshlab. */
    public static final String[] DAY_SHORT = {"Du", "Se", "Ch", "Pa", "Ju", "Sh", "Ya"};
    /** DAY_SHORT tartibidagi indeksni Calendar.DAY_OF_WEEK ga o'girish. */
    public static final int[] DAY_CAL = {
            Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY,
            Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY};

    public int id;
    public int hour = 7;
    public int minute = 0;
    /** Bit i (0..6) — DAY_SHORT[i] kuni yoqilgan. 0 bo'lsa signal bir martalik. */
    public int days = 0;
    public boolean enabled = true;
    public String label = "";
    public int strictness = 1;
    /** Kamera ishlamay qolsa, necha daqiqadan so'ng zaxira chiqish ochilsin. 0 — hech qachon. */
    public int fallbackMin = 15;
    public final List<Mission> missions = new ArrayList<Mission>();

    public double threshold() {
        int s = strictness;
        if (s < 0) {
            s = 0;
        }
        if (s >= THRESHOLDS.length) {
            s = THRESHOLDS.length - 1;
        }
        return THRESHOLDS[s];
    }

    public boolean dayOn(int i) {
        return (days & (1 << i)) != 0;
    }

    public void toggleDay(int i) {
        days ^= (1 << i);
    }

    public String timeText() {
        return String.format("%02d:%02d", hour, minute);
    }

    public String daysText() {
        if (days == 0) {
            return "Bir marta";
        }
        if ((days & 0x7F) == 0x7F) {
            return "Har kuni";
        }
        if ((days & 0x7F) == 0x1F) {
            return "Ish kunlari";
        }
        if ((days & 0x7F) == 0x60) {
            return "Dam olish kunlari";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if (dayOn(i)) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(DAY_SHORT[i]);
            }
        }
        return sb.toString();
    }

    public String missionsText() {
        if (missions.isEmpty()) {
            return "Vazifa yo'q";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < missions.size(); i++) {
            if (i > 0) {
                sb.append("  →  ");
            }
            sb.append(missions.get(i).label);
        }
        return sb.toString();
    }

    // ------------------------------------------------------------- JSON

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("hour", hour);
        o.put("minute", minute);
        o.put("days", days);
        o.put("enabled", enabled);
        o.put("label", label);
        o.put("strictness", strictness);
        o.put("fallbackMin", fallbackMin);
        JSONArray arr = new JSONArray();
        for (int i = 0; i < missions.size(); i++) {
            arr.put(missions.get(i).toJson());
        }
        o.put("missions", arr);
        return o;
    }

    public static Alarm fromJson(JSONObject o) {
        Alarm a = new Alarm();
        a.id = o.optInt("id");
        a.hour = o.optInt("hour", 7);
        a.minute = o.optInt("minute", 0);
        a.days = o.optInt("days", 0);
        a.enabled = o.optBoolean("enabled", true);
        a.label = o.optString("label", "");
        a.strictness = o.optInt("strictness", 1);
        a.fallbackMin = o.optInt("fallbackMin", 15);
        JSONArray arr = o.optJSONArray("missions");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.optJSONObject(i);
                if (m != null) {
                    a.missions.add(Mission.fromJson(m));
                }
            }
        }
        return a;
    }

    public Alarm copy() {
        Alarm a = new Alarm();
        a.id = id;
        a.hour = hour;
        a.minute = minute;
        a.days = days;
        a.enabled = enabled;
        a.label = label;
        a.strictness = strictness;
        a.fallbackMin = fallbackMin;
        for (int i = 0; i < missions.size(); i++) {
            Mission m = missions.get(i);
            a.missions.add(new Mission(m.id, m.label));
        }
        return a;
    }
}
