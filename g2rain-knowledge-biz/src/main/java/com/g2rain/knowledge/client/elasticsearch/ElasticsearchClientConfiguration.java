package com.g2rain.knowledge.client.elasticsearch;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import org.apache.http.HttpHost;
import org.apache.http.auth.AuthScope;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.impl.client.BasicCredentialsProvider;
import org.elasticsearch.client.RestClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.URI;

@Configuration
@EnableConfigurationProperties(ElasticsearchProperties.class)
public class ElasticsearchClientConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "g2rain.knowledge.elasticsearch", name = "enabled", havingValue = "false", matchIfMissing = true)
    public ElasticsearchKnowledgeClient noOpElasticsearchKnowledgeClient() {
        return new NoOpElasticsearchKnowledgeClient();
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(prefix = "g2rain.knowledge.elasticsearch", name = "enabled", havingValue = "true")
    public RestClient elasticsearchRestClient(ElasticsearchProperties properties) {
        URI uri = URI.create(properties.getUri());
        BasicCredentialsProvider credentials = new BasicCredentialsProvider();
        credentials.setCredentials(AuthScope.ANY,
            new UsernamePasswordCredentials(properties.getUsername(), properties.getPassword()));
        return RestClient.builder(new HttpHost(uri.getHost(), uri.getPort(), uri.getScheme()))
            .setHttpClientConfigCallback(http -> http.setDefaultCredentialsProvider(credentials))
            .build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "g2rain.knowledge.elasticsearch", name = "enabled", havingValue = "true")
    public ElasticsearchClient elasticsearchClient(RestClient restClient) {
        return new ElasticsearchClient(new RestClientTransport(restClient, new JacksonJsonpMapper()));
    }

    @Bean
    @ConditionalOnProperty(prefix = "g2rain.knowledge.elasticsearch", name = "enabled", havingValue = "true")
    public ElasticsearchKnowledgeClient restElasticsearchKnowledgeClient(
        ElasticsearchClient elasticsearchClient, ElasticsearchProperties properties) {
        return new RestElasticsearchKnowledgeClient(elasticsearchClient, properties);
    }
}
