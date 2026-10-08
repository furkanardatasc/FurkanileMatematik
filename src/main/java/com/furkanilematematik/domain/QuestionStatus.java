package com.furkanilematematik.domain;

public enum QuestionStatus {
    WAITING("Bekliyor", "waiting"),
    ANSWERED("Cevaplandı", "answered"),
    SOLVED("Çözüldü", "solved");

    private final String label;
    private final String cssClass;

    QuestionStatus(String label, String cssClass) {
        this.label = label;
        this.cssClass = cssClass;
    }

    public String getLabel() {
        return label;
    }

    public String getCssClass() {
        return cssClass;
    }
}
