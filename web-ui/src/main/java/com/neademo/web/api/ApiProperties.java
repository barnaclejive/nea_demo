package com.neademo.web.api;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** How to reach api-service (app.api in application.yml). */
@ConfigurationProperties("app.api")
public record ApiProperties(String baseUrl, String apiKey, Duration connectTimeout, Duration readTimeout) {
}
