package com.neademo.web.api;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ExchangeFunction;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

/**
 * The website's single gateway to api-service. Every call sends the website's API key.
 *
 * Three kinds of call:
 * - {@link #get}: typed JSON for server-rendered pages; throws {@link ApiException}.
 * - {@link #status} and {@link #fleetStatus}: used by the shell on every page; never throw.
 * - {@link #forward}: the raw pass-through behind /ui/data/** for page JavaScript and downloads.
 */
@Component
public class ApiClient {

    private static final Logger log = LoggerFactory.getLogger(ApiClient.class);
    private static final String API_KEY_HEADER = "X-API-Key";
    private static final String API_ROOT = "/api/v1";

    private final RestClient http;
    private final String baseUrl;

    public ApiClient(RestClient.Builder builder, ApiProperties properties) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
        requestFactory.setReadTimeout(properties.readTimeout());

        this.baseUrl = properties.baseUrl();
        this.http = builder
                .baseUrl(baseUrl)
                .defaultHeader(API_KEY_HEADER, properties.apiKey())
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * GET a JSON object from the API.
     *
     * @param path  the path below /api/v1, for example {@code "/farms/FARM01"}
     * @param query query parameters; entries with a null value are left out. May be null.
     * @param type  the record (or class) the JSON is read into
     * @throws ApiException if the API is down or answers with an error status
     */
    public <T> T get(String path, Map<String, ?> query, Class<T> type) {
        return get(path, query, ParameterizedTypeReference.forType(type));
    }

    /** As above, for generic types: {@code new ParameterizedTypeReference<List<Farm>>() {}}. */
    public <T> T get(String path, Map<String, ?> query, ParameterizedTypeReference<T> type) {
        try {
            return http.get().uri(builder -> apiUri(builder, path, query)).retrieve().body(type);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            throw new ApiException(status,
                    "The API answered " + status + " for " + path + ": " + e.getResponseBodyAsString(), e);
        } catch (RestClientException e) {
            throw new ApiException(0, "The API could not be reached for " + path + ": " + e.getMessage(), e);
        }
    }

    /** Never throws: an API that is down or rejects the key is reported as unreachable. */
    public ApiStatus status() {
        try {
            StatusResponse body = get("/status", null, StatusResponse.class);
            if (body == null) {
                return ApiStatus.unreachable();
            }
            return new ApiStatus(true, body.service(), body.time(), body.client(), body.database());
        } catch (ApiException e) {
            log.warn("API status check failed: {}", e.getMessage());
            return ApiStatus.unreachable();
        }
    }

    /** Never throws: the filter bar must render even when the API is down. */
    public FleetStatus fleetStatus() {
        try {
            FleetStatusResponse body = get("/fleet/status", null, FleetStatusResponse.class);
            if (body == null) {
                return FleetStatus.unavailable();
            }
            return new FleetStatus(true, body.dataThrough(), body.dataFrom(), body.farmCount(),
                    body.turbineCount(), body.reportingTurbines(), body.thresholds());
        } catch (ApiException e) {
            log.warn("Fleet status check failed: {}", e.getMessage());
            return FleetStatus.unavailable();
        }
    }

    /**
     * GET from the API without interpreting the answer: the handler receives the API's
     * response (status, headers and body stream) whatever its status, so it can be copied
     * to the browser as it arrives.
     *
     * @param path     the path below /api/v1, already URL-encoded
     * @param rawQuery the query string as the browser sent it (already encoded), or null
     * @throws RestClientException      if the API cannot be reached
     * @throws IllegalArgumentException if path and query do not form a valid URL
     */
    public <T> T forward(String path, String rawQuery, ExchangeFunction<T> handler) {
        URI uri = URI.create(baseUrl + API_ROOT + path + (rawQuery == null ? "" : "?" + rawQuery));
        return http.get().uri(uri).exchange(handler);
    }

    /** Builds /api/v1{path}?name=value..., encoding each value. */
    private static URI apiUri(UriBuilder builder, String path, Map<String, ?> query) {
        builder.path(API_ROOT + path);
        Map<String, Object> values = new HashMap<>();
        if (query != null) {
            query.forEach((name, value) -> {
                if (value != null) {
                    builder.queryParam(name, "{" + name + "}");
                    values.put(name, value);
                }
            });
        }
        return builder.build(values);
    }

    private record StatusResponse(String service, Instant time, String client, ApiStatus.Database database) {
    }

    private record FleetStatusResponse(Instant dataThrough, Instant dataFrom, int farmCount, int turbineCount,
                                       int reportingTurbines, FleetStatus.Thresholds thresholds) {
    }
}
