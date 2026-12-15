package com.g2rain.knowledge.client.model;

import com.g2rain.common.json.JsonCodecFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ConfiguredKnowledgeChatClient temperature")
class ConfiguredKnowledgeChatClientTemperatureTest {

    @Test
    @DisplayName("缺省 temperature 为 0，请求体带上")
    void requestCarriesTemperature() {
        KnowledgeAnswerProperties properties = new KnowledgeAnswerProperties();
        assertThat(properties.getTemperature()).isEqualTo(0d);

        String json = JsonCodecFactory.instance().obj2str(new ConfiguredKnowledgeChatClient.ChatRequest(
            "m1",
            List.of(new ConfiguredKnowledgeChatClient.Message("user", "hi")),
            properties.getTemperature()
        ));
        Map<String, Object> body = JsonCodecFactory.instance().str2map(json);
        assertThat(body.get("model")).isEqualTo("m1");
        assertThat(((Number) body.get("temperature")).doubleValue()).isEqualTo(0d);
    }
}
