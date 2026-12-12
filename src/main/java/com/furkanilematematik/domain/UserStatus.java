package com.furkanilematematik.domain;

public enum UserStatus {
    ACTIVE,
    /** Öğretmen hesabı yönetici onayı bekliyor. */
    PENDING,
    /** Yönetici hesabı dondurdu: giriş yapamaz. */
    DISABLED
}
