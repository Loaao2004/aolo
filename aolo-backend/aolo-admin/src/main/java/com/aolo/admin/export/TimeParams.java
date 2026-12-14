package com.aolo.admin.export;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/**
 * 导出接口的时间参数解析：支持 yyyy-MM-dd、yyyy-MM-dd HH:mm:ss、ISO（带 T）。
 * endOfDay=true 时按「不含次日零点」处理，供查询使用 &lt; end。
 */
public final class TimeParams {

    private TimeParams() {
    }

    public static LocalDateTime parse(String value, boolean endOfDay) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim().replace('T', ' ');
        try {
            if (text.length() == 10) {
                LocalDate date = LocalDate.parse(text);
                return endOfDay ? date.plusDays(1).atStartOfDay() : date.atStartOfDay();
            }
            if (text.length() == 16) {
                text = text + ":00";
            }
            return LocalDateTime.parse(text.replace(' ', 'T'));
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
