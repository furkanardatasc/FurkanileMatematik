package com.furkanilematematik.service;

/** Kullanıcıya olduğu gibi gösterilebilecek hata (ör. "Bu davet kodu geçersiz"). */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
