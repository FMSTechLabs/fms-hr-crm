package com.fms.hr_crm.common.feign;

import feign.RequestInterceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/** Registers {@link AuthorizationForwardingInterceptor} for every Feign client in servlet services. */
@AutoConfiguration
@ConditionalOnClass(RequestInterceptor.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class FeignAuthForwardingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AuthorizationForwardingInterceptor authorizationForwardingInterceptor() {
        return new AuthorizationForwardingInterceptor();
    }
}
