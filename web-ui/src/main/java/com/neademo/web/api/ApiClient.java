package com.neademo.web.api;

import java.net.http.HttpClient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * The website's single gateway to api-service. Every call sends the website's
 * API key. Add one method here per API operation the pages need.
 */
@Component
public class ApiClient {

    private static final Logger log = LoggerFactory.getLogger(ApiClient.class);
    private static final String API_KEY_HEADER = "X-API-Key";

    private final RestClient http;

    public ApiClient(RestClient.Builder builder, ApiProperties properties) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
        requestFactory.setReadTimeout(properties.readTimeout());

        this.http = builder
                .baseUrl(properties.baseUrl())
                .defaultHeader(API_KEY_HEADER, properties.apiKey())
                .requestFactory(requestFactory)
                .build();
    }

    /** Never throws: an API that is down or rejects the key is reported as unreachable. */
    public ApiStatus status() {
        try {
            Response body = http.get().uri("/api/v1/status").retrieve().body(Response.class);
            if (body == null) {
                return ApiStatus.unreachable();
            }
            return new ApiStatus(true, body.service(), body.time(), body.client(), body.database());
        } catch (RestClientException e) {
            log.warn("API status check failed: {}", e.getMessage());
            return ApiStatus.unreachable();
        }
    }

    private record Response(String service, java.time.Instant time, String client, ApiStatus.Database database) {
    }
}
