package com.furkanilematematik.service;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.function.Predicate;

/** Davet kodları (öğretmen ve veli). Karışabilecek karakterler (0/O, 1/I) yok; kolay yazılsın diye 6 karakter. */
final class InviteCodes {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int LENGTH = 6;
    private static final SecureRandom RANDOM = new SecureRandom();

    private InviteCodes() {
    }

    /** @param taken kod zaten kullanılıyor mu? */
    static String generate(Predicate<String> taken) {
        String code;
        do {
            StringBuilder sb = new StringBuilder(LENGTH);
            for (int i = 0; i < LENGTH; i++) {
                sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            }
            code = sb.toString();
        } while (taken.test(code));
        return code;
    }

    static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }
}
