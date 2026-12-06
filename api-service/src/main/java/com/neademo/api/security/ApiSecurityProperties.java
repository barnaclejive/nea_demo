package com.neademo.api.security;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * API keys from application.yml, keyed by client name
 * (app.security.api-clients.&lt;client-name&gt; = &lt;key&gt;).
 */
@ConfigurationProperties("app.security")
public record ApiSecurityProperties(Map<String, String> apiClients) {

    public ApiSecurityProperties {
        apiClients = apiClients == null ? Map.of() : Map.copyOf(apiClients);
    }
}
