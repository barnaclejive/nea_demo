package com.neademo.web.api;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

/**
 * How the browser reaches the API: GET /ui/data/x?y is answered with the API's
 * GET /api/v1/x?y. The website adds the API key, so the key never reaches the browser,
 * and only signed-in users get here (see SecurityConfig).
 *
 * The body is copied as it arrives, so a large CSV export is never held in memory.
 */
@RestController
public class DataProxyController {

    public static final String PREFIX = "/ui/data";

    private static final Logger log = LoggerFactory.getLogger(DataProxyController.class);

    private final ApiClient api;

    public DataProxyController(ApiClient api) {
        this.api = api;
    }

    @GetMapping(PREFIX + "/**")
    public void forward(HttpServletRequest request, HttpServletResponse response) throws IOException {
        // The undecoded path, so an encoded character is passed on exactly as it was sent.
        String path = request.getRequestURI().substring(request.getContextPath().length() + PREFIX.length());
        if (path.contains("..") || path.toLowerCase().contains("%2e")) {
            sendError(response, 400, "BAD_REQUEST", "Invalid path");
            return;
        }
        try {
            api.forward(path, request.getQueryString(), (apiRequest, apiResponse) -> {
                response.setStatus(apiResponse.getStatusCode().value());
                copyHeader(apiResponse.getHeaders(), response, HttpHeaders.CONTENT_TYPE);
                copyHeader(apiResponse.getHeaders(), response, HttpHeaders.CONTENT_DISPOSITION);
                apiResponse.getBody().transferTo(response.getOutputStream());
                return null;
            });
        } catch (IllegalArgumentException e) {
            sendError(response, 400, "BAD_REQUEST", "Invalid path or query");
        } catch (RestClientException e) {
            log.warn("Could not forward {} to the API: {}", path, e.getMessage());
            if (!response.isCommitted()) {
                sendError(response, 503, "API_UNAVAILABLE", "The API service is not reachable");
            }
        }
    }

    private static void copyHeader(HttpHeaders from, HttpServletResponse to, String name) {
        String value = from.getFirst(name);
        if (value != null) {
            to.setHeader(name, value);
        }
    }

    /** Errors use the same JSON shape as the API's own. */
    private static void sendError(HttpServletResponse response, int status, String error, String message)
            throws IOException {
        response.resetBuffer();
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"" + error + "\",\"message\":\"" + message + "\"}");
    }
}
