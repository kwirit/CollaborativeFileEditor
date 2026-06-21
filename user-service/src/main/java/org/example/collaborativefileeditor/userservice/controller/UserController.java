package org.example.collaborativefileeditor.userservice.controller;

import org.example.collaborativefileeditor.userservice.dto.*;
import org.example.collaborativefileeditor.userservice.security.JwtWebFilter;
import org.example.collaborativefileeditor.userservice.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public Mono<TokenResponse> register(@RequestBody RegisterRequest request) {
        return userService.register(request);
    }

    @PostMapping("/login")
    public Mono<TokenResponse> login(@RequestBody LoginRequest request) {
        log.info("LOGIN request for email={}", request.email());
        return userService.login(request)
                .doOnSuccess(r -> log.info("LOGIN success for {}", request.email()))
                .doOnError(e -> log.warn("LOGIN failed for {}: {}", request.email(), e.getMessage()));
    }

    @GetMapping("/me")
    public Mono<UserResponse> me(ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        log.info("/me userId={}", userId);
        return userService.getById(userId);
    }

    @GetMapping("/ping")
    public Mono<Map<String, String>> ping() {
        return Mono.just(Map.of("status", "pong"));
    }

    @GetMapping("/{id}")
    public Mono<UserResponse> getById(@PathVariable UUID id) {
        return userService.getById(id);
    }

    @GetMapping("/search")
    public Mono<UserResponse> searchByEmail(@RequestParam("email") String email) {
        return userService.getByEmail(email)
                .switchIfEmpty(Mono.error(
                        new org.springframework.web.server.ResponseStatusException(
                                org.springframework.http.HttpStatus.NOT_FOUND, "User not found")));
    }
}
