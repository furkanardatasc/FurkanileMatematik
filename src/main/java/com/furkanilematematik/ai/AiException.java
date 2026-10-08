package com.furkanilematematik.ai;

/** Yapay zeka çağrısı başarısız oldu. Mesaj öğretmene gösterilir. */
public class AiException extends RuntimeException {

    public AiException(String message) {
        super(message);
    }

    public AiException(String message, Throwable cause) {
        super(message, cause);
    }
}
