package com.g2rain.knowledge.task;

import com.g2rain.knowledge.dao.po.KnowledgeTaskPo;
import com.g2rain.knowledge.task.ProcessStageArtifactValidator.Stage;
import com.g2rain.knowledge.task.ProcessStageArtifactValidator.StageArtifacts;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcessStageArtifactValidatorTest {

    @Test
    void successWithoutArtifactsCannotSkip() {
        KnowledgeTaskPo task = new KnowledgeTaskPo();
        task.setParseStatus("SUCCESS");
        task.setEmbeddingStatus("SUCCESS");
        task.setAnnotationStatus("SUCCESS");
        task.setIndexStatus("FAILED");

        StageArtifacts missing = StageArtifacts.none();
        assertFalse(ProcessStageArtifactValidator.canSkip(Stage.PARSE, task, missing));
        assertFalse(ProcessStageArtifactValidator.canSkip(Stage.EMBEDDING, task, missing));
        assertFalse(ProcessStageArtifactValidator.canSkip(Stage.INDEX, task, missing));
    }

    @Test
    void successWithValidArtifactsCanSkip() {
        KnowledgeTaskPo task = new KnowledgeTaskPo();
        task.setParseStatus("SUCCESS");
        task.setEmbeddingStatus("SUCCESS");
        task.setAnnotationStatus("SKIPPED");
        task.setIndexStatus("SUCCESS");

        StageArtifacts ok = new StageArtifacts(true, true, true, true);
        assertTrue(ProcessStageArtifactValidator.canSkip(Stage.PARSE, task, ok));
        assertTrue(ProcessStageArtifactValidator.canSkip(Stage.EMBEDDING, task, ok));
        assertTrue(ProcessStageArtifactValidator.canSkip(Stage.ANNOTATION, task, ok));
        assertTrue(ProcessStageArtifactValidator.canSkip(Stage.INDEX, task, ok));
    }

    @Test
    void memoryOnlyEmbeddingIsNotRecoverable() {
        KnowledgeTaskPo task = new KnowledgeTaskPo();
        task.setEmbeddingStatus("SUCCESS");
        // embeddingArtifactsValid=false 表示仅有内存向量
        StageArtifacts memoryOnly = new StageArtifacts(true, false, true, false);
        assertFalse(ProcessStageArtifactValidator.canSkip(Stage.EMBEDDING, task, memoryOnly));
    }
}
