package com.furkanilematematik.domain;

import java.util.List;
import java.util.Locale;

/** Çoktan seçmeli sorular için şık yardımcıları. */
public final class AnswerKey {

    private static final List<String> LETTERS = List.of("A", "B", "C", "D", "E");

    private AnswerKey() {
    }

    /** 4 → [A, B, C, D] */
    public static List<String> letters(Integer choiceCount) {
        if (choiceCount == null || choiceCount < 2) {
            return List.of();
        }
        return LETTERS.subList(0, Math.min(choiceCount, LETTERS.size()));
    }

    /** Geçerli bir şık harfi ise büyük harfle döner, değilse null. */
    public static String normalizeChoice(String choice, Integer choiceCount) {
        if (choice == null || choice.isBlank()) {
            return null;
        }
        String letter = choice.strip().substring(0, 1).toUpperCase(Locale.ROOT);
        return letters(choiceCount).contains(letter) ? letter : null;
    }

    /** 2-5 arası şık sayısı, şıksız soru için null. */
    public static Integer normalizeCount(Integer choiceCount) {
        if (choiceCount == null || choiceCount < 2) {
            return null;
        }
        return Math.min(choiceCount, LETTERS.size());
    }
}
