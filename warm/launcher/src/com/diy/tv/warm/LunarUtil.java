package com.diy.tv.warm;

import android.icu.util.ChineseCalendar;

/** 农历日期文案（使用系统 ICU 的 ChineseCalendar，Android 8+ 自带，无需网络）。 */
public class LunarUtil {
    private static final String[] MONTHS = {
            "正月", "二月", "三月", "四月", "五月", "六月",
            "七月", "八月", "九月", "十月", "冬月", "腊月"
    };
    private static final String[] DAYS = {
            "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
            "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
            "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    };

    /** 今天的农历，例如「农历十一月十七」「农历闰六月初一」；失败返回空串。 */
    public static String today() {
        return forTime(System.currentTimeMillis());
    }

    public static String forTime(long millis) {
        try {
            ChineseCalendar cc = new ChineseCalendar();
            cc.setTimeInMillis(millis);
            int m = cc.get(ChineseCalendar.MONTH);
            int d = cc.get(ChineseCalendar.DAY_OF_MONTH) - 1;
            boolean leap = cc.get(ChineseCalendar.IS_LEAP_MONTH) == 1;
            if (m < 0 || m >= 12 || d < 0 || d >= 30) return "";
            return "农历" + (leap ? "闰" : "") + MONTHS[m] + DAYS[d];
        } catch (Throwable t) {
            return "";
        }
    }
}
