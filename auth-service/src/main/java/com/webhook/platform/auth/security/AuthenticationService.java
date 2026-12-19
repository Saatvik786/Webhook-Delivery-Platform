package com.webhook.platform.auth.security;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.auth.config.AuthProperties;
import com.webhook.platform.auth.exception.AuthExceptions;
import com.webhook.platform.auth.outbox.OutboxWriter;
import com.webhook.platform.auth.security.dto.LoginRequest;
import com.webhook.platform.auth.security.dto.RegisterRequest;
import com.webhook.platform.auth.security.dto.TokenResponse;
import com.webhook.platform.auth.tenant.Tenant;
import com.webhook.platform.auth.tenant.TenantRepository;
import com.webhook.platform.auth.tenant.TenantStatus;
import com.webhook.platform.auth.token.RefreshToken;
import com.webhook.platform.auth.token.RefreshTokenRepository;
import com.webhook.platform.auth.token.TokenHasher;
import com.webhook.platform.auth.user.User;
import com.webhook.platform.auth.user.UserRepository;
import com.webhook.platform.auth.user.UserRole;
import com.webhook.platform.auth.user.UserStatus;

@Service
public class AuthenticationService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtSigner jwtSigner;
    private final TokenHasher tokenHasher;
    private final AuthProperties properties;
    private final OutboxWriter outboxWriter;

    public AuthenticationService(
            TenantRepository tenantRepository,
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtSigner jwtSigner,
            TokenHasher tokenHasher,
            AuthProperties properties,
            OutboxWriter outboxWriter) {
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtSigner = jwtSigner;
        this.tokenHasher = tokenHasher;
        this.properties = properties;
        this.outboxWriter = outboxWriter;
    }

    @Transactional
    public TokenResponse register(RegisterRequest request) {
        String slug = request.tenantSlug().toLowerCase();
        if (tenantRepository.findBySlug(slug).isPresent()) {
            throw AuthExceptions.conflict("Tenant slug already exists");
        }
        Instant now = Instant.now();
        Tenant tenant = tenantRepository.save(
                new Tenant(UUID.randomUUID(), request.tenantName(), slug, TenantStatus.ACTIVE, now));
        String email = request.email().toLowerCase();
        User admin = userRepository.save(new User(
                UUID.randomUUID(),
                tenant.getId(),
                email,
                passwordEncoder.encode(request.password()),
                UserRole.ADMIN,
                UserStatus.ACTIVE,
                now));
        outboxWriter.appendTenantCreated(tenant, email, now);
        return issueUserTokens(admin);
    }

    @Transactional
    public TokenResponse login(LoginRequest request) {
        Tenant tenant = tenantRepository
                .findBySlug(request.tenantSlug().toLowerCase())
                .filter(t -> t.getStatus() == TenantStatus.ACTIVE)
                .orElseThrow(() -> AuthExceptions.unauthorized("Invalid credentials"));
        User user = userRepository
                .findByTenantIdAndEmail(tenant.getId(), request.email().toLowerCase())
                .orElseThrow(() -> AuthExceptions.unauthorized("Invalid credentials"));
        if (user.getStatus() != UserStatus.ACTIVE
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw AuthExceptions.unauthorized("Invalid credentials");
        }
        return issueUserTokens(user);
    }

    @Transactional
    public TokenResponse refresh(String rawRefreshToken) {
        String hash = tokenHasher.hash(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository
                .findByTokenHash(hash)
                .orElseThrow(() -> AuthExceptions.unauthorized("Invalid refresh token"));
        Instant now = Instant.now();
        if (!stored.isActive(now)) {
            throw AuthExceptions.unauthorized("Invalid refresh token");
        }
        User user = userRepository
                .findById(stored.getUserId())
                .orElseThrow(() -> AuthExceptions.unauthorized("Invalid refresh token"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw AuthExceptions.unauthorized("Invalid refresh token");
        }
        stored.revoke(now);
        return issueUserTokens(user);
    }

    private TokenResponse issueUserTokens(User user) {
        Instant now = Instant.now();
        String accessToken = jwtSigner.signUserToken(
                user.getId(), user.getTenantId(), user.getRole().name(), properties.getJwt().getAccessTokenTtl());
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        refreshTokenRepository.save(new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                tokenHasher.hash(refreshToken),
                now.plus(properties.getJwt().getRefreshTokenTtl()),
                now));
        return new TokenResponse(
                accessToken, refreshToken, "Bearer", properties.getJwt().getAccessTokenTtl().toSeconds());
    }
}
