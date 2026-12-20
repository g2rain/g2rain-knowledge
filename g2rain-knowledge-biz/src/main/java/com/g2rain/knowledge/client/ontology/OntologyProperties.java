package com.g2rain.knowledge.client.ontology;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "g2rain.knowledge.ontology")
public class OntologyProperties {

    /** 未配置 base-url 时视为未部署 Ontology，全部增强降级。 */
    private boolean enabled = false;
    private String baseUrl = "";
    private String connectTimeout = "3s";
    private String readTimeout = "5s";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(String connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public String getReadTimeout() {
        return readTimeout;
    }

    public void setReadTimeout(String readTimeout) {
        this.readTimeout = readTimeout;
    }
}
