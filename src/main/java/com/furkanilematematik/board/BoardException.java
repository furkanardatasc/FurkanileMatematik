package com.furkanilematematik.board;

/** Tahta işlemi reddedildi; mesaj kullanıcıya gösterilir (400). */
public class BoardException extends RuntimeException {
    public BoardException(String message) {
        super(message);
    }
}
