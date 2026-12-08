package com.g2rain.knowledge.client.model;

import com.g2rain.web.client.PrincipalHeaderInterceptor;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Builds RestClient instances for internal Model Nexus OpenAI-compatible calls.
 * Propagates the current principal headers via {@link PrincipalHeaderInterceptor};
 * never injects vendor provider credentials.
 */
final class ModelNexusRestClients {
    private ModelNexusRestClients() {
    }

    static RestClient create(Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return RestClient.builder()
            .requestFactory(factory)
            .requestInterceptor(new PrincipalHeaderInterceptor())
            .build();
    }
}
