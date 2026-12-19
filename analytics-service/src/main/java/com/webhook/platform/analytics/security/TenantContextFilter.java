package com.webhook.platform.analytics.security;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.webhook.platform.common.security.JwtClaimNames;
import com.webhook.platform.common.security.TenantContext;
import com.webhook.platform.common.security.TenantContextHolder;

@Component
public class TenantContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
                String tenantId = jwt.getClaimAsString(JwtClaimNames.TENANT_ID);
                if (tenantId != null && !tenantId.isBlank()) {
                    TenantContextHolder.set(new TenantContext(
                            UUID.fromString(tenantId),
                            UUID.fromString(jwt.getSubject()),
                            jwt.getClaimAsString(JwtClaimNames.ROLE),
                            jwt.getClaimAsString(JwtClaimNames.TOKEN_TYPE)));
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
        }
    }
}
