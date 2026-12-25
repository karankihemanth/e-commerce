package com.banglestore.banglestorebackend.util;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

public final class IdGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter ORDER_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final char[] ORDER_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();

    private IdGenerator() {
    }

    public static String nextId(String prefix) {
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        return prefix + "-" + HexFormat.of().withUpperCase().formatHex(bytes);
    }

    public static String nextOrderNumber() {
        String datePart = LocalDate.now().format(ORDER_DATE);
        StringBuilder suffix = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            suffix.append(ORDER_CHARS[RANDOM.nextInt(ORDER_CHARS.length)]);
        }
        return "BNG-" + datePart + "-" + suffix;
    }

    public static String nextGuestCartToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
