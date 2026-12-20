package com.kinetic.app.data.local;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class DateUtils {
    private static final String[] ARABIC_DAYS = {"أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت"};
    private static final String[] ARABIC_MONTHS = {
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    };

    private DateUtils() {}

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public static String daysOffset(int deltaDays) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, deltaDays);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
    }

    public static String prettyTodayAr() {
        Calendar c = Calendar.getInstance();
        String dayName = ARABIC_DAYS[c.get(Calendar.DAY_OF_WEEK) - 1];
        int dayNum = c.get(Calendar.DAY_OF_MONTH);
        String month = ARABIC_MONTHS[c.get(Calendar.MONTH)];
        return dayName + " · " + dayNum + " " + month;
    }

    public static String shortDayLabelAr(int deltaDays) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, deltaDays);
        return ARABIC_DAYS[c.get(Calendar.DAY_OF_WEEK) - 1];
    }

    public static String dayNumber(int deltaDays) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, deltaDays);
        return String.valueOf(c.get(Calendar.DAY_OF_MONTH));
    }

    public static List<String> last7DaysIso() {
        List<String> list = new ArrayList<>();
        for (int i = -6; i <= 0; i++) {
            list.add(daysOffset(i));
        }
        return list;
    }

    public static String shortDateLabel(String isoDate) {
        if (isoDate == null || isoDate.length() < 10) return "";
        return isoDate.substring(5); // MM-dd
    }
}
