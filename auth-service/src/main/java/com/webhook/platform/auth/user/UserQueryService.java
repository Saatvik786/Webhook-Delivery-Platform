package com.webhook.platform.auth.user;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.auth.exception.AuthExceptions;
import com.webhook.platform.auth.tenant.TenantRepository;
import com.webhook.platform.auth.user.dto.MeResponse;
import com.webhook.platform.common.security.JwtClaimNames;
import com.webhook.platform.common.security.TenantContext;
import com.webhook.platform.common.security.TenantContextHolder;

@Service
public class UserQueryService {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;

    public UserQueryService(UserRepository userRepository, TenantRepository tenantRepository) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
    }

    @Transactional(readOnly = true)
    public MeResponse me() {
        TenantContext context = TenantContextHolder.require();
        if (!JwtClaimNames.TOKEN_TYPE_USER.equals(context.tokenType())) {
            throw AuthExceptions.forbidden("User token required");
        }
        User user = userRepository
                .findByIdAndTenantId(context.principalId(), context.tenantId())
                .orElseThrow(() -> AuthExceptions.notFound("User not found"));
        String slug = tenantRepository.findById(context.tenantId()).map(tenant -> tenant.getSlug()).orElse("");
        return new MeResponse(user.getId(), user.getTenantId(), slug, user.getEmail(), user.getRole().name());
    }
}
