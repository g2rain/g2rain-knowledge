package com.g2rain.knowledge.client.elasticsearch;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "g2rain.knowledge.elasticsearch")
public class ElasticsearchProperties {

    private boolean enabled = false;
    private String uri = "http://elasticsearch:9200";
    private String username = "knowledge_service";
    private String password = "";
    private String writeAlias = "g2rain_knowledge_chunks_write";
    private String readAlias = "g2rain_knowledge_chunks_read";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getUri() {
        return uri;
    }

    public void setUri(String uri) {
        this.uri = uri;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getWriteAlias() {
        return writeAlias;
    }

    public void setWriteAlias(String writeAlias) {
        this.writeAlias = writeAlias;
    }

    public String getReadAlias() {
        return readAlias;
    }

    public void setReadAlias(String readAlias) {
        this.readAlias = readAlias;
    }
}
