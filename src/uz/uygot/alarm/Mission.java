package uz.uygot.alarm;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.List;

/** Signalni o'chirish uchun bajarilishi shart bo'lgan bitta vazifa. */
public class Mission {

    /** Tayyor vazifalar ro'yxati — foydalanuvchi shundan tanlaydi. */
    public static final String[] PRESETS = {
            "Rakovina — yuzimni yuvaman",
            "Xojatxona",
            "Muzlatgich ichi",
            "Choynak / plita",
            "Tish cho'tkasi",
            "Oshxona lavabosi",
            "Vannaxona oynasi",
            "Kirish eshigi",
    };

    public long id;
    public String label;

    public Mission(long id, String label) {
        this.id = id;
        this.label = label;
    }

    public static Mission create(String label) {
        return new Mission(System.currentTimeMillis() + (long) (Math.random() * 100000), label);
    }

    /** Shu vazifaning namuna barmoq izlari saqlanadigan fayl. */
    public File refFile(Context ctx) {
        return new File(new File(ctx.getFilesDir(), "refs"), "m" + id + ".bin");
    }

    public boolean hasRefs(Context ctx) {
        return refCount(ctx) > 0;
    }

    public int refCount(Context ctx) {
        List<Descriptor> l = Descriptor.loadAll(refFile(ctx));
        return l.size();
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("label", label);
        return o;
    }

    public static Mission fromJson(JSONObject o) {
        return new Mission(o.optLong("id"), o.optString("label", "Vazifa"));
    }
}
