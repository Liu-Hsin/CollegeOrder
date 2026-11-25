package com.collegeorder.catalog;

import java.time.LocalTime;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 营业时间解析器。支持 `07:00-21:00`、`7:00~21:00`、`09:00—22:30` 等写法，
 * 结束时间早于开始时间视为跨零点（如 `17:00-02:00`）。
 *
 * <p>解析不出来一律返回 empty，调用方（定时任务）跳过该店铺，保持人工设置的状态，
 * 避免商家随手填了句"全天"就被系统强行关店。
 */
public final class BusinessHours {

    private static final Pattern RANGE = Pattern.compile(
            "^(\\d{1,2}):(\\d{2})\\s*[-~～—]\\s*(\\d{1,2}):(\\d{2})$");

    private BusinessHours() {
    }

    public record Window(LocalTime open, LocalTime close) {

        public boolean contains(LocalTime time) {
            if (open.equals(close)) {
                return true;
            }
            if (close.isAfter(open)) {
                return !time.isBefore(open) && time.isBefore(close);
            }
            // 跨零点：例如 17:00-02:00
            return !time.isBefore(open) || time.isBefore(close);
        }
    }

    public static Optional<Window> parse(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String normalized = text.trim()
                .replace('：', ':')
                .replace('－', '-');
        Matcher matcher = RANGE.matcher(normalized);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            int openHour = Integer.parseInt(matcher.group(1));
            int openMinute = Integer.parseInt(matcher.group(2));
            int closeHour = Integer.parseInt(matcher.group(3));
            int closeMinute = Integer.parseInt(matcher.group(4));
            if (openHour > 23 || closeHour > 23 || openMinute > 59 || closeMinute > 59) {
                return Optional.empty();
            }
            return Optional.of(new Window(
                    LocalTime.of(openHour, openMinute),
                    LocalTime.of(closeHour, closeMinute)));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
