package com.g2rain.knowledge.domain;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class KnowledgeTagRequestGuardTest {

    @Test
    void rejectsNonEmptyAllTagCodes() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> KnowledgeTagRequestGuard.rejectNonEmptyFilters(List.of("after_sales"), null));
        assertEquals(KnowledgeErrorCode.TAG_FILTER_REMOVED.code(), ex.getErrorCode());
    }

    @Test
    void allowsAbsentOrEmptyFilters() {
        assertDoesNotThrow(() -> KnowledgeTagRequestGuard.rejectNonEmptyFilters(null, null));
        assertDoesNotThrow(() -> KnowledgeTagRequestGuard.rejectNonEmptyFilters(List.of(), List.of()));
        assertDoesNotThrow(() -> KnowledgeTagRequestGuard.rejectNonEmptyFilters(List.of(" "), List.of("")));
    }

    @Test
    void rejectsNonEmptyWriteTags() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> KnowledgeTagRequestGuard.rejectNonEmptyWriteTags(List.of("t1")));
        assertEquals(KnowledgeErrorCode.TAG_WRITE_REMOVED.code(), ex.getErrorCode());
    }
}
