package com.broker.auth.service;

import com.broker.auth.dto.AuthResponse;
import com.broker.auth.dto.LoginRequest;
import com.broker.auth.dto.RegisterRequest;
import com.broker.auth.model.RefreshToken;
import com.broker.auth.model.User;
import com.broker.auth.repository.RefreshTokenRepository;
import com.broker.auth.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final RestClient.Builder restClientBuilder;
    private final TransactionTemplate transactionTemplate;

    @Value("${jwt.refresh-token-expiry-days}")
    private int refreshTokenExpiryDays;

    @Value("${broker.wallet-service-url}")
    private String walletServiceUrl;

    public AuthService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository,
                       JwtService jwtService, PasswordEncoder passwordEncoder,
                       RestClient.Builder restClientBuilder, TransactionTemplate transactionTemplate) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.restClientBuilder = restClientBuilder;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Register: 1) commit user to DB, 2) create wallet via HTTP, 3) issue tokens.
     * If wallet creation fails, compensate by deleting the user.
     */
    public AuthResponse register(RegisterRequest request) {
        // TX 1: Save user to DB (committed)
        User user = transactionTemplate.execute(status -> {
            if (userRepository.existsByEmail(request.getEmail().toLowerCase())) {
                throw new IllegalArgumentException("Email already registered");
            }
            User newUser = User.builder()
                    .userId(UUID.randomUUID())
                    .email(request.getEmail().toLowerCase().trim())
                    .passwordHash(passwordEncoder.encode(request.getPassword()))
                    .fullName(request.getFullName().trim())
                    .build();
            return userRepository.save(newUser);
        });

        // Step 2: Create wallet via HTTP (user is now committed in DB)
        try {
            restClientBuilder.baseUrl(walletServiceUrl).build()
                    .post()
                    .uri("/internal/wallet/create")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("userId", user.getUserId()))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            // Compensate: delete the user since wallet creation failed
            log.error("Wallet creation failed for user {} — compensating by deleting user", user.getUserId(), e);
            transactionTemplate.executeWithoutResult(status -> userRepository.delete(user));
            throw new RuntimeException("Wallet creation failed — registration rolled back", e);
        }

        // TX 3: Issue tokens (user + wallet both exist)
        return transactionTemplate.execute(status -> buildAuthResponse(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));

        if (!"ACTIVE".equals(user.getStatus())) {
            throw new IllegalArgumentException("Account is suspended");
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid email or password");
        }

        return buildAuthResponse(user);
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        String tokenHash = hashToken(rawRefreshToken);

        RefreshToken stored = refreshTokenRepository.findByTokenHashAndRevokedFalse(tokenHash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired refresh token"));

        if (stored.getExpiresAt().isBefore(Instant.now())) {
            stored.setRevoked(true);
            refreshTokenRepository.save(stored);
            throw new IllegalArgumentException("Refresh token expired");
        }

        // Rotate: revoke old, issue new
        stored.setRevoked(true);
        refreshTokenRepository.save(stored);

        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (!"ACTIVE".equals(user.getStatus())) {
            throw new IllegalArgumentException("Account is suspended");
        }

        return buildAuthResponse(user);
    }

    @Transactional
    public void logout(String accessToken) {
        jwtService.blacklist(accessToken);
    }

    private AuthResponse buildAuthResponse(User user) {
        String accessToken = jwtService.generateAccessToken(user.getUserId(), user.getEmail());
        String rawRefreshToken = jwtService.generateRefreshTokenString();

        // Store hashed refresh token in DB
        RefreshToken refreshTokenEntity = RefreshToken.builder()
                .tokenId(UUID.randomUUID())
                .userId(user.getUserId())
                .tokenHash(hashToken(rawRefreshToken))
                .expiresAt(Instant.now().plus(Duration.ofDays(refreshTokenExpiryDays)))
                .build();

        refreshTokenRepository.save(refreshTokenEntity);

        return AuthResponse.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .accessToken(accessToken)
                .refreshToken(rawRefreshToken)
                .expiresIn(jwtService.getAccessTokenExpirySeconds())
                .build();
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
