package com.banglestore.banglestorebackend.util;

import java.util.regex.Pattern;

public final class InputValidator {

    public static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,185}\\.[A-Za-z]{2,15}$");
    public static final Pattern PHONE = Pattern.compile("^\\+?[0-9]{10,15}$");
    public static final Pattern COUNTRY_CODE = Pattern.compile("^[A-Z]{2}$");
    public static final Pattern POSTAL_CODE = Pattern.compile("^[A-Za-z0-9 -]{4,12}$");
    public static final Pattern PERSON_NAME = Pattern.compile("^[\\p{L}][\\p{L} .'-]{1,119}$");
    public static final Pattern PASSWORD = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z\\d\\s])\\S{10,72}$"
    );
    public static final Pattern OTP_SIX = Pattern.compile("^[0-9]{6}$");
    public static final Pattern BUSINESS_ID = Pattern.compile("^[A-Z]{3}-[A-Za-z0-9-]{4,46}$");
    public static final Pattern ORDER_NUMBER = Pattern.compile("^BNG-[0-9]{8}-[A-Z0-9]{6,12}$");
    public static final Pattern IMAGE_FILENAME = Pattern.compile("^[a-z0-9_]{1,80}_[0-9]{17}\\.(jpg|jpeg|png)$");
    public static final Pattern GUEST_TOKEN = Pattern.compile("^[A-Za-z0-9_-]{24,128}$");
    public static final Pattern IDEMPOTENCY_KEY = Pattern.compile("^[A-Za-z0-9:_-]{8,128}$");

    private InputValidator() {
    }

    public static boolean isValidEmail(String email) {
        return email != null && email.length() <= 254 && EMAIL.matcher(email).matches();
    }

    public static boolean isValidPhone(String phone) {
        return phone != null && PHONE.matcher(phone).matches();
    }

    public static boolean isValidImageFilename(String filename) {
        return filename != null
                && !InputSanitizer.hasPathTraversal(filename)
                && IMAGE_FILENAME.matcher(filename).matches();
    }

    public static boolean isValidGuestToken(String token) {
        return token != null && GUEST_TOKEN.matcher(token).matches();
    }

    public static boolean isValidIdempotencyKey(String key) {
        return key != null && IDEMPOTENCY_KEY.matcher(key).matches();
    }

    public static boolean isSafeHttpUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        return url.startsWith("https://") || url.startsWith("http://localhost:") || url.startsWith("http://127.0.0.1:");
    }
}
