package com.furkanilematematik.domain;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

/** Ekranda gösterilen tarih metinleri ("5 dk önce", "14 Ekim Salı", "17:00"). */
public final class TimeLabels {

    public static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");
    private static final Locale TR = Locale.forLanguageTag("tr-TR");
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZONE);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM EEEE", TR);
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");

    private TimeLabels() {
    }

    public static String full(Instant instant) {
        return instant == null ? "" : FULL.format(instant);
    }

    public static String relative(Instant instant) {
        if (instant == null) {
            return "";
        }
        Duration ago = Duration.between(instant, Instant.now());
        if (ago.toMinutes() < 1) {
            return "az önce";
        }
        if (ago.toMinutes() < 60) {
            return ago.toMinutes() + " dk önce";
        }
        if (ago.toHours() < 24) {
            return ago.toHours() + " saat önce";
        }
        if (ago.toDays() < 7) {
            return ago.toDays() + " gün önce";
        }
        return full(instant);
    }

    /** "Bugün · 14 Ekim Salı", "Yarın · 15 Ekim Çarşamba", "16 Ekim Perşembe" */
    public static String day(LocalDate date) {
        LocalDate today = LocalDate.now(ZONE);
        String label = DAY.format(date);
        if (date.equals(today)) {
            return "Bugün · " + label;
        }
        return date.equals(today.plusDays(1)) ? "Yarın · " + label : label;
    }

    public static String day(Instant instant) {
        return day(instant.atZone(ZONE).toLocalDate());
    }

    public static String dayName(int isoDayOfWeek) {
        return DayOfWeek.of(isoDayOfWeek).getDisplayName(TextStyle.FULL, TR);
    }

    public static String hour(LocalTime time) {
        return time == null ? "" : HOUR.format(time);
    }

    public static String hour(Instant instant) {
        return HOUR.format(instant.atZone(ZONE));
    }
}
