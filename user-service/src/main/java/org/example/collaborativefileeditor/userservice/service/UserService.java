package org.example.collaborativefileeditor.userservice.service;

import org.example.collaborativefileeditor.common.security.JwtUtil;
import org.example.collaborativefileeditor.userservice.dto.*;
import org.example.collaborativefileeditor.userservice.model.User;
import org.example.collaborativefileeditor.userservice.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtUtil jwtUtil) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    public Mono<TokenResponse> register(RegisterRequest request) {
        Mono<Void> emailCheck = userRepository.findByEmail(request.email())
                .flatMap(u -> Mono.<Void>error(
                        new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use")))
                .then();

        Mono<Void> usernameCheck = userRepository.findByUsername(request.username())
                .flatMap(u -> Mono.<Void>error(
                        new ResponseStatusException(HttpStatus.CONFLICT, "Username already in use")))
                .then();

        return emailCheck
                .then(usernameCheck)
                .then(Mono.defer(() -> {
                    User user = new User(
                            UUID.randomUUID(),
                            request.username(),
                            request.email(),
                            passwordEncoder.encode(request.password()),
                            Instant.now()
                    );
                    return userRepository.save(user);
                }))
                .map(user -> new TokenResponse(jwtUtil.generateToken(user.getId())));
    }

    public Mono<TokenResponse> login(LoginRequest request) {
        Logger log = LoggerFactory.getLogger(UserService.class);
        return userRepository.findByEmail(request.email())
                .switchIfEmpty(Mono.defer(() -> {
                    log.warn("LOGIN: user not found by email: {}", request.email());
                    return Mono.error(
                            new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
                }))
                .flatMap(user -> {
                    log.info("LOGIN: found user {}, hash={}", user.getEmail(), user.getPasswordHash());
                    boolean matches = passwordEncoder.matches(request.password(), user.getPasswordHash());
                    log.info("LOGIN: password matches={}", matches);
                    if (!matches) {
                        return Mono.error(
                                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
                    }
                    return Mono.just(new TokenResponse(jwtUtil.generateToken(user.getId())));
                });
    }

    public Mono<UserResponse> getById(UUID id) {
        return userRepository.findById(id)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")))
                .map(user -> new UserResponse(user.getId(), user.getUsername(), user.getEmail(), user.getCreatedAt()));
    }

    public Mono<UserResponse> getByEmail(String email) {
        return userRepository.findByEmail(email)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")))
                .map(user -> new UserResponse(user.getId(), user.getUsername(), user.getEmail(), user.getCreatedAt()));
    }
}
