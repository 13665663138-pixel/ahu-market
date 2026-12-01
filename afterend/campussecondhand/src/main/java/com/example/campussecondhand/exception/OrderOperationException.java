package com.example.campussecondhand.exception;

public class OrderOperationException extends RuntimeException {
    private final int code;

    public OrderOperationException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
