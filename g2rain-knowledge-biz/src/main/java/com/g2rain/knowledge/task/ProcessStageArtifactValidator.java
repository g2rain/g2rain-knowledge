package com.g2rain.knowledge.task;

import com.g2rain.knowledge.dao.po.KnowledgeTaskPo;

/**
 * PROCESS 阶段恢复：SUCCESS 仅表示历史意图，必须校验产物后才可跳过。
 */
public final class ProcessStageArtifactValidator {

    public enum Stage {
        PARSE, EMBEDDING, ANNOTATION, INDEX
    }

    private ProcessStageArtifactValidator() {
    }

    public static boolean canSkip(Stage stage, KnowledgeTaskPo task, StageArtifacts artifacts) {
        if (task == null || artifacts == null) {
            return false;
        }
        return switch (stage) {
            case PARSE -> isSuccess(task.getParseStatus()) && artifacts.parseArtifactsValid();
            case EMBEDDING -> isSuccess(task.getEmbeddingStatus()) && artifacts.embeddingArtifactsValid();
            case ANNOTATION -> isSkipped(task.getAnnotationStatus())
                || (isSuccess(task.getAnnotationStatus()) && artifacts.annotationArtifactsValid());
            case INDEX -> isSuccess(task.getIndexStatus()) && artifacts.indexArtifactsValid();
        };
    }

    private static boolean isSuccess(String status) {
        return "SUCCESS".equalsIgnoreCase(status);
    }

    private static boolean isSkipped(String status) {
        return "SKIPPED".equalsIgnoreCase(status);
    }

    /**
     * 各阶段可验证产物；内存向量不算可恢复 embedding 产物。
     */
    public record StageArtifacts(
        boolean parseArtifactsValid,
        boolean embeddingArtifactsValid,
        boolean annotationArtifactsValid,
        boolean indexArtifactsValid
    ) {
        public static StageArtifacts none() {
            return new StageArtifacts(false, false, false, false);
        }
    }
}
