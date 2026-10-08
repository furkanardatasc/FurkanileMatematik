package com.furkanilematematik.domain;

/** Sorunun yapay zeka analizinin durumu. Analiz hiç başlamadıysa alan boştur (null). */
public enum AiStatus {
    PENDING,
    DONE,
    FAILED,
    /** Fotoğraf okunamadı ya da matematik sorusu değil. */
    UNREADABLE
}
