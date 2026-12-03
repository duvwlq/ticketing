package com.stageflow.ticketing.common.transport;

import com.stageflow.ticketing.common.security.SecurityErrorResponseWriter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(SecureTransportProperties.class)
public class SecureTransportConfig {

    @Bean
    SecureTransportFilter secureTransportFilter(
            SecureTransportProperties properties,
            SecurityErrorResponseWriter errorResponseWriter
    ) {
        return new SecureTransportFilter(properties, errorResponseWriter);
    }

    @Bean
    FilterRegistrationBean<SecureTransportFilter> secureTransportFilterRegistration(
            SecureTransportFilter filter
    ) {
        FilterRegistrationBean<SecureTransportFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
