package org.example.collaborativefileeditor.userservice.security;

import org.example.collaborativefileeditor.common.security.JwtUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Set;
import java.util.UUID;

@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class JwtWebFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtWebFilter.class);
    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/users/register",
            "/api/users/login",
            "/api/users/ping"
    );

    private final JwtUtil jwtUtil;

    public JwtWebFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        log.debug("JwtWebFilter processing: {} {}", exchange.getRequest().getMethod(), path);

        if (PUBLIC_PATHS.contains(path)) {
            log.debug("JwtWebFilter: public path, passing through");
            return chain.filter(exchange);
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("JwtWebFilter: no Bearer token, returning 401");
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }

        String token = authHeader.substring(7).trim();
        return jwtUtil.validateToken(token)
                .flatMap(userId -> {
                    log.debug("JwtWebFilter: token valid for userId={}", userId);
                    exchange.getAttributes().put("userId", userId);
                    return chain.filter(exchange);
                })
                .onErrorResume(e -> {
                    if (e instanceof ResponseStatusException) {
                        return Mono.error(e);
                    }
                    log.warn("JwtWebFilter: token validation failed: {}", e.getMessage());
                    exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                    return exchange.getResponse().setComplete();
                });
    }

    public static UUID getUserId(ServerWebExchange exchange) {
        return exchange.getAttribute("userId");
    }
}
