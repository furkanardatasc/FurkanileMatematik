package com.furkanilematematik.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Tutarları Türkçe biçimde gösterir: 1500 → "1.500 ₺", 1250.5 → "1.250,50 ₺". */
public final class Money {

    private static final DecimalFormatSymbols TR = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("tr-TR"));

    private Money() {
    }

    public static String format(BigDecimal amount) {
        if (amount == null) {
            return "—";
        }
        BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
        boolean whole = value.stripTrailingZeros().scale() <= 0;
        DecimalFormat format = new DecimalFormat(whole ? "#,##0" : "#,##0.00", TR);
        return format.format(value) + " ₺";
    }
}
