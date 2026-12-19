package com.webhook.platform.analytics.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.webhook.platform.analytics.security.TenantContextFilter;

@Configuration
public class FilterRegistrationConfig {

    @Bean
    FilterRegistrationBean<TenantContextFilter> disableTenantFilterServletRegistration(TenantContextFilter filter) {
        FilterRegistrationBean<TenantContextFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
