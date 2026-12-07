import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

import uz.uygot.alarm.Alarm;
import uz.uygot.alarm.Scheduler;

/**
 * Scheduler.nextTrigger sinovi — oddiy JVM'da (android.jar faqat classpath'da
 * turadi, uning metodlari chaqirilmaydi).
 */
public final class SchedTest {

    static int fails;

    static long at(int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance();
        c.set(y, mo - 1, d, h, mi, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static String fmt(long t) {
        return new SimpleDateFormat("EEE dd.MM HH:mm", Locale.US).format(t);
    }

    static void check(String name, Alarm a, long now, String expect) {
        long got = Scheduler.nextTrigger(a, now);
        String s = fmt(got);
        boolean ok = s.equals(expect);
        if (!ok) {
            fails++;
        }
        System.out.printf("%-34s hozir %s -> %s   %s%n",
                name, fmt(now), s, ok ? "OK" : "XATO (kutilgan " + expect + ")");
    }

    static Alarm make(int h, int m, int days) {
        Alarm a = new Alarm();
        a.hour = h;
        a.minute = m;
        a.days = days;
        return a;
    }

    public static void main(String[] args) {
        // 2026-11-27 — juma
        System.out.println("Nazorat: 27.11.2026 = "
                + new SimpleDateFormat("EEEE", Locale.US).format(at(2026, 11, 27, 12, 0)));
        System.out.println();

        check("Har kuni 07:00, juma 06:00",
                make(7, 0, 0x7F), at(2026, 11, 27, 6, 0), "Fri 27.11 07:00");
        check("Har kuni 07:00, juma 08:00",
                make(7, 0, 0x7F), at(2026, 11, 27, 8, 0), "Sat 28.11 07:00");
        check("Ish kunlari 07:00, juma 08:00",
                make(7, 0, 0x1F), at(2026, 11, 27, 8, 0), "Mon 30.11 07:00");
        check("Ish kunlari 07:00, shanba 08:00",
                make(7, 0, 0x1F), at(2026, 11, 28, 8, 0), "Mon 30.11 07:00");
        check("Bir martalik 07:00, juma 08:00",
                make(7, 0, 0), at(2026, 11, 27, 8, 0), "Sat 28.11 07:00");
        check("Bir martalik 07:00, juma 06:00",
                make(7, 0, 0), at(2026, 11, 27, 6, 0), "Fri 27.11 07:00");
        check("Faqat yakshanba 06:30, juma",
                make(6, 30, 0x40), at(2026, 11, 27, 8, 0), "Sun 29.11 06:30");
        check("Faqat yakshanba 06:30, yakshanba 06:00",
                make(6, 30, 0x40), at(2026, 11, 29, 6, 0), "Sun 29.11 06:30");
        check("Faqat yakshanba 06:30, yakshanba 07:00",
                make(6, 30, 0x40), at(2026, 11, 29, 7, 0), "Sun 06.12 06:30");
        check("Faqat dushanba 05:15, dushanba 05:15",
                make(5, 15, 0x01), at(2026, 11, 30, 5, 15), "Mon 07.12 05:15");
        check("Dam olish kunlari 09:00, juma",
                make(9, 0, 0x60), at(2026, 11, 27, 23, 0), "Sat 28.11 09:00");

        System.out.println();
        System.out.println("daysText tekshiruvi:");
        System.out.println("  0x7F -> " + make(7, 0, 0x7F).daysText());
        System.out.println("  0x1F -> " + make(7, 0, 0x1F).daysText());
        System.out.println("  0x60 -> " + make(7, 0, 0x60).daysText());
        System.out.println("  0x00 -> " + make(7, 0, 0x00).daysText());
        System.out.println("  0x41 -> " + make(7, 0, 0x41).daysText());

        if (!make(7, 0, 0x7F).daysText().equals("Har kuni")) {
            fails++;
        }
        if (!make(7, 0, 0x1F).daysText().equals("Ish kunlari")) {
            fails++;
        }
        if (!make(7, 0, 0x41).daysText().equals("Du, Ya")) {
            fails++;
        }

        System.out.println();
        System.out.println(fails == 0 ? "NATIJA: O'TDI" : "NATIJA: " + fails + " ta XATO");
        if (fails != 0) {
            System.exit(1);
        }
    }
}
