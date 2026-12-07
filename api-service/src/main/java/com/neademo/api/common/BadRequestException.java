package com.neademo.api.common;

/** A request parameter is missing its meaning (for example a range that ends before it starts). Becomes a 400. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
