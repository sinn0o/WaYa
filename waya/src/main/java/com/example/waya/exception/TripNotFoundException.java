package com.example.waya.exception;

public class TripNotFoundException extends RuntimeException {

    public TripNotFoundException(String token) {
        super("No trip found for token: " + token);
    }
}
