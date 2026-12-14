package com.furkanilematematik.domain;

/** Öğretmenin bir aydaki üyelik durumu. */
public enum SubscriptionStatus {
    /** Yönetici hiç ödemez. */
    EXEMPT("Muaf", "badge-muted"),
    /** Ücret alma kapalı: herkes ücretsiz. */
    FREE("Ücretsiz", "badge-muted"),
    PAID("Ödedi", "badge-solved"),
    PENDING("Onay bekliyor", "badge-waiting"),
    UNPAID("Ödemedi", "badge-debt");

    private final String label;
    private final String cssClass;

    SubscriptionStatus(String label, String cssClass) {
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
