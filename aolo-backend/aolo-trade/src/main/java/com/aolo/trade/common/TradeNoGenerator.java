package com.aolo.trade.common;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 交易类单号生成：前缀 + 时间戳 + 4 位随机数。
 */
public final class TradeNoGenerator {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private TradeNoGenerator() {
    }

    public static String generate(String prefix) {
        return prefix + LocalDateTime.now().format(FORMATTER)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
