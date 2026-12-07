package com.neademo.web.api;

/**
 * The one exception {@link ApiClient#get} throws: the API could not be reached, or it
 * answered with an error status. Pages may catch it to show a partial page; if they
 * do not, {@code ShellAdvice} renders a friendly error page.
 */
public class ApiException extends RuntimeException {

    private final int status;

    public ApiException(int status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    /** The API's HTTP status, or 0 when the API could not be reached at all. */
    public int status() {
        return status;
    }

    /** True when the API answered 404, for example for an unknown farm or turbine code. */
    public boolean notFound() {
        return status == 404;
    }
}
