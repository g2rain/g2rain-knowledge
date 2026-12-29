package com.g2rain.knowledge;

import com.g2rain.common.id.IdGenerator;
import com.g2rain.http.HttpServiceAutoConfiguration;
import com.g2rain.identity.IdGeneratorAutoConfiguration;
import com.g2rain.identity.IdGeneratorRestClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class IdentityClientAutoConfigurationTest {

    @Test
    void registersDistributedIdGeneratorWithKnowledgeRuntimeDependencies() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                RestClientAutoConfiguration.class,
                HttpServiceAutoConfiguration.class,
                IdGeneratorAutoConfiguration.class))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(IdGeneratorRestClient.class);
                assertThat(context).hasSingleBean(IdGenerator.class);
            });
    }
}
