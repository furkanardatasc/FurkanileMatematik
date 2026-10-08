package com.furkanilematematik.domain;

public enum WeeklyLessonStatus {
    /** Öğrenci istedi, öğretmen onayı bekleniyor. */
    REQUESTED("Onay bekliyor", "waiting"),
    ACTIVE("Her hafta", "solved"),
    REJECTED("Reddedildi", "muted"),
    /** Öğretmen haftalık dersi bitirdi. */
    ENDED("Bitti", "muted");

    private final String label;
    private final String cssClass;

    WeeklyLessonStatus(String label, String cssClass) {
        this.label = label;
        this.cssClass = cssClass;
    }

    /** Bu durumdaki ders haftalık programda saati doldurur. */
    public boolean isBlocking() {
        return this == REQUESTED || this == ACTIVE;
    }

    public String getLabel() {
        return label;
    }

    public String getCssClass() {
        return cssClass;
    }
}
