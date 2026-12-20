package com.g2rain.knowledge.client.ontology;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 只读 HTTP 适配 Ontology semantic 接口。任何异常均降级为空结果，禁止重试风暴。
 */
public class HttpOntologySemanticClient implements OntologySemanticClient {

    private static final Logger log = LoggerFactory.getLogger(HttpOntologySemanticClient.class);
    private static final int MAX_MENTIONS = 5;

    private final RestClient restClient;

    public HttpOntologySemanticClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public OntologyAvailability checkAvailable(Long ontologyOrganId, String ontologyCode, String lang) {
        try {
            Map<String, Object> body = restClient.get()
                .uri(uriBuilder -> uriBuilder
                    .path("/semantic/manifest")
                    .queryParam("ontology", ontologyCode)
                    .queryParam("lang", lang == null ? "zh-CN" : lang)
                    .queryParamIfPresent("organId", java.util.Optional.ofNullable(ontologyOrganId))
                    .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
            if (body == null || body.isEmpty()) {
                return OntologyAvailability.unavailable("EMPTY_MANIFEST");
            }
            return OntologyAvailability.ok();
        } catch (RuntimeException exception) {
            log.warn("ontology availability check failed: ontologyCode={}", ontologyCode);
            return OntologyAvailability.unavailable("PROBE_FAILED");
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<ResolvedMention> resolve(Long ontologyOrganId, String ontologyCode, String lang, List<String> mentions) {
        return resolveVersion(ontologyOrganId, ontologyCode, lang, 0, mentions);
    }

    @Override
    public List<ResolvedMention> resolveVersion(Long ontologyOrganId, String ontologyCode, String lang,
                                                int versionNo, List<String> mentions) {
        if (mentions == null || mentions.isEmpty()) {
            return List.of();
        }
        List<String> limited = mentions.stream()
            .filter(m -> m != null && !m.isBlank())
            .map(String::trim)
            .distinct()
            .limit(MAX_MENTIONS)
            .toList();
        if (limited.isEmpty()) {
            return List.of();
        }
        try {
            Map<String, Object> request = new LinkedHashMap<>();
            request.put("ontology", ontologyCode);
            request.put("lang", lang == null ? "zh-CN" : lang);
            if (ontologyOrganId != null) {
                request.put("organId", ontologyOrganId);
            }
            if (versionNo > 0) request.put("versionNo", versionNo);
            request.put("mentions", limited);
            Map<String, Object> body = restClient.post()
                .uri("/semantic/resolve")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
            if (body == null) {
                return List.of();
            }
            Object hits = body.get("hits");
            if (!(hits instanceof List<?> list)) {
                Object data = body.get("data");
                if (data instanceof Map<?, ?> dataMap) {
                    hits = dataMap.get("hits");
                }
            }
            if (!(hits instanceof List<?> hitList)) {
                return List.of();
            }
            List<ResolvedMention> resolved = new ArrayList<>();
            for (Object raw : hitList) {
                if (!(raw instanceof Map<?, ?> hit)) {
                    continue;
                }
                String status = stringVal(hit.get("status"));
                if (!"MATCHED".equalsIgnoreCase(status)) {
                    continue;
                }
                String strategy = stringVal(hit.get("matchStrategy"));
                if (strategy == null) {
                    strategy = stringVal(hit.get("strategy"));
                }
                if (!"CODE".equalsIgnoreCase(strategy) && !"LABEL".equalsIgnoreCase(strategy)) {
                    continue;
                }
                if (!(hit.get("detail") instanceof Map<?, ?> detail)) { continue; }
                boolean deprecated = Boolean.TRUE.equals(detail.get("deprecated"))
                    || "true".equalsIgnoreCase(stringVal(detail.get("deprecated")));
                if (deprecated) {
                    continue;
                }
                String code = stringVal(detail.get("code"));
                if (code == null || code.isBlank()) {
                    continue;
                }
                resolved.add(new ResolvedMention(
                    stringVal(hit.get("mention")),
                    stringVal(detail.get("preferredName")),
                    code,
                    stringVal(detail.get("kind")),
                    strategy == null ? "LABEL" : strategy,
                    false
                ));
            }
            return resolved;
        } catch (RuntimeException exception) {
            log.warn("ontology resolve failed: ontologyCode={}", ontologyCode);
            return List.of();
        }
    }

    private static String stringVal(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
