package com.g2rain.knowledge.client.model;

import com.g2rain.http.InternalHttpClients;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Builds RestClient instances for internal Model Nexus OpenAI-compatible calls.
 * Uses {@link InternalHttpClients} so principal headers are already attached;
 * never injects vendor provider credentials.
 */
final class ModelNexusRestClients {
    private ModelNexusRestClients() {
    }

    static RestClient create(InternalHttpClients internalHttpClients, Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return internalHttpClients.restClient()
            .requestFactory(factory)
            .build();
    }
}
