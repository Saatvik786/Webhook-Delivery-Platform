package com.webhook.platform.auth.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.webhook.platform.auth.security.InternalGatewaySecretFilter;
import com.webhook.platform.auth.security.TenantContextFilter;

@Configuration
public class FilterRegistrationConfig {

    @Bean
    FilterRegistrationBean<InternalGatewaySecretFilter> disableInternalFilterServletRegistration(
            InternalGatewaySecretFilter filter) {
        FilterRegistrationBean<InternalGatewaySecretFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    FilterRegistrationBean<TenantContextFilter> disableTenantFilterServletRegistration(TenantContextFilter filter) {
        FilterRegistrationBean<TenantContextFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
