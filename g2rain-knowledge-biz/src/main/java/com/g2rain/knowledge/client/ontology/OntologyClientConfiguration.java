package com.g2rain.knowledge.client.ontology;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(OntologyProperties.class)
public class OntologyClientConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "g2rain.knowledge.ontology", name = "enabled", havingValue = "false", matchIfMissing = true)
    public OntologySemanticClient noOpOntologySemanticClient() {
        return new NoOpOntologySemanticClient();
    }

    @Bean
    @ConditionalOnProperty(prefix = "g2rain.knowledge.ontology", name = "enabled", havingValue = "true")
    public OntologySemanticClient httpOntologySemanticClient(OntologyProperties properties) {
        if (!StringUtils.hasText(properties.getBaseUrl())) {
            return new NoOpOntologySemanticClient();
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(parseDuration(properties.getConnectTimeout(), Duration.ofSeconds(3)));
        factory.setReadTimeout(parseDuration(properties.getReadTimeout(), Duration.ofSeconds(5)));
        RestClient client = RestClient.builder()
            .baseUrl(trimSlash(properties.getBaseUrl()))
            .requestFactory(factory)
            .build();
        return new HttpOntologySemanticClient(client);
    }

    private static Duration parseDuration(String raw, Duration fallback) {
        if (!StringUtils.hasText(raw)) {
            return fallback;
        }
        try {
            return Duration.parse("PT" + raw.trim().toUpperCase());
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
