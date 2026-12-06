package com.neademo.web.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Website logins from application.yml (app.security.users). */
@ConfigurationProperties("app.security")
public record AppUsersProperties(List<User> users) {

    public AppUsersProperties {
        users = users == null ? List.of() : List.copyOf(users);
    }

    public record User(String username, String password, List<String> roles) {
    }
}
