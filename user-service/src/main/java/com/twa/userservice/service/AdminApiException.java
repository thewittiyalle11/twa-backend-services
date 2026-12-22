package com.twa.userservice.service;

public class AdminApiException extends RuntimeException {
    private final int status;

    public AdminApiException(String message, int status) {
        super(message);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }
}
