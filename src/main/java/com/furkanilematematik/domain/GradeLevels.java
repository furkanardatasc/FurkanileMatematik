package com.furkanilematematik.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class GradeLevels {

    /** Kayıt formundaki seçenekler: 1 → "1. sınıf (İlkokul)" ... */
    public static final Map<Integer, String> OPTIONS;

    static {
        Map<Integer, String> options = new LinkedHashMap<>();
        for (int grade = 1; grade <= 12; grade++) {
            options.put(grade, label(grade) + " (" + stage(grade) + ")");
        }
        OPTIONS = Collections.unmodifiableMap(options);
    }

    private GradeLevels() {
    }

    public static String label(int grade) {
        return grade + ". sınıf";
    }

    public static String stage(int grade) {
        if (grade <= 4) {
            return "İlkokul";
        }
        return grade <= 8 ? "Ortaokul" : "Lise";
    }
}
