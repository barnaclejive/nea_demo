package com.neademo.web.config;

/** Role names used for authorization. Configure them per user in application.yml. */
public final class Roles {

    public static final String ADMIN = "ADMIN";
    public static final String OPERATOR = "OPERATOR";
    public static final String VIEWER = "VIEWER";

    private Roles() {
    }
}
