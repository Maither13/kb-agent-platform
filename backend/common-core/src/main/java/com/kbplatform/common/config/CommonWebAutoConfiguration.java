package com.kbplatform.common.config;

import com.kbplatform.common.web.FeignHeaderInterceptor;
import com.kbplatform.common.web.GlobalExceptionHandler;
import com.kbplatform.common.web.TraceIdAndUserFilter;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class CommonWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public TraceIdAndUserFilter traceIdAndUserFilter() {
        return new TraceIdAndUserFilter();
    }

    @Bean
    @ConditionalOnMissingBean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RequestInterceptor.class)
    static class FeignConfig {
        @Bean
        @ConditionalOnMissingBean
        public RequestInterceptor feignHeaderInterceptor(
                @Value("${app.internal-token:kb-internal-dev-token-change-in-prod}") String internalToken) {
            return new FeignHeaderInterceptor(internalToken);
        }
    }
}
