package com.neademo.api.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates a request when its X-API-Key header matches a configured client key.
 * The authenticated principal is the client's name (for example "web-ui").
 * Requests without a valid key are left unauthenticated and rejected later by
 * the authorization rules in {@link SecurityConfig}.
 */
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";
    public static final String ROLE_API_CLIENT = "ROLE_API_CLIENT";

    private final Map<String, String> keysByClient;

    public ApiKeyAuthFilter(Map<String, String> keysByClient) {
        this.keysByClient = keysByClient;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String presented = request.getHeader(HEADER);
        if (presented != null && !presented.isBlank()) {
            findClient(presented).ifPresent(client -> {
                var authentication = UsernamePasswordAuthenticationToken.authenticated(
                        client, null, List.of(new SimpleGrantedAuthority(ROLE_API_CLIENT)));
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);
            });
        }
        chain.doFilter(request, response);
    }

    private Optional<String> findClient(String presented) {
        byte[] presentedBytes = presented.getBytes(StandardCharsets.UTF_8);
        String match = null;
        // Check every key with a constant-time comparison so response time
        // does not reveal how much of a key was correct.
        for (Map.Entry<String, String> entry : keysByClient.entrySet()) {
            byte[] expected = entry.getValue().getBytes(StandardCharsets.UTF_8);
            if (MessageDigest.isEqual(expected, presentedBytes)) {
                match = entry.getKey();
            }
        }
        return Optional.ofNullable(match);
    }
}
