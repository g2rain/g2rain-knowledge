package com.g2rain.knowledge.controller;

import com.g2rain.common.model.Result;
import com.g2rain.knowledge.service.KnowledgeIndexBackfillService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/knowledge_ops/index")
@ConditionalOnProperty(prefix = "g2rain.knowledge.backfill", name = "enabled", havingValue = "true")
public class KnowledgeIndexBackfillController {

    private final KnowledgeIndexBackfillService backfill;

    public KnowledgeIndexBackfillController(KnowledgeIndexBackfillService backfill) {
        this.backfill = backfill;
    }

    @PostMapping("/backfill")
    public Result<KnowledgeIndexBackfillService.Page> backfill(
        @RequestParam(required = false) @Positive Long revisionId,
        @RequestParam(defaultValue = "0") @PositiveOrZero long afterId,
        @RequestParam(defaultValue = "5") @Min(1) @Max(20) int limit,
        @RequestParam(defaultValue = "true") boolean dryRun) {
        return Result.success(backfill.run(revisionId, afterId, limit, dryRun));
    }
}
