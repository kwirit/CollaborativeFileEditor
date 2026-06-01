package org.example.collaborativefileeditor.userservice.controller;

import org.example.collaborativefileeditor.userservice.dto.*;
import org.example.collaborativefileeditor.userservice.security.JwtWebFilter;
import org.example.collaborativefileeditor.userservice.service.UserService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UserController {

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
        return userService.login(request);
    }

    @GetMapping("/me")
    public Mono<UserResponse> me(ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return userService.getById(userId);
    }

    @GetMapping("/{id}")
    public Mono<UserResponse> getById(@PathVariable UUID id) {
        return userService.getById(id);
    }
}
