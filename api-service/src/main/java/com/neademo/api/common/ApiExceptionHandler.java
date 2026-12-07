package com.neademo.api.common;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Turns errors into the contract's shape: {@code { "error": ..., "message": ... }}. */
@RestControllerAdvice
public class ApiExceptionHandler {

    public record ApiError(String error, String message) {
    }

    @ExceptionHandler(NotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ApiError notFound(NotFoundException e) {
        return new ApiError("NOT_FOUND", e.getMessage());
    }

    @ExceptionHandler(BadRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError badRequest(BadRequestException e) {
        return new ApiError("BAD_REQUEST", e.getMessage());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError missingParameter(MissingServletRequestParameterException e) {
        return new ApiError("BAD_REQUEST", "Parameter '" + e.getParameterName() + "' is required");
    }

    /** For example a time that is not ISO-8601, or an unknown anomaly type. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError wrongType(MethodArgumentTypeMismatchException e) {
        return new ApiError("BAD_REQUEST", "Parameter '" + e.getName() + "' has an invalid value: " + e.getValue());
    }
}
