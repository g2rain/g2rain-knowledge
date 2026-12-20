package com.g2rain.knowledge.domain;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;

import java.util.Collection;

/**
 * RQ-009：禁止依赖「未知字段忽略」扩大检索范围；非空标签条件必须明确拒绝。
 */
public final class KnowledgeTagRequestGuard {

    private KnowledgeTagRequestGuard() {
    }

    public static void rejectNonEmptyFilters(Collection<String> allTagCodes, Collection<String> anyTagCodes) {
        if (hasNonEmpty(allTagCodes) || hasNonEmpty(anyTagCodes)) {
            throw new BusinessException(KnowledgeErrorCode.TAG_FILTER_REMOVED);
        }
    }

    public static void rejectNonEmptyWriteTags(Collection<String> tags) {
        if (hasNonEmpty(tags)) {
            throw new BusinessException(KnowledgeErrorCode.TAG_WRITE_REMOVED);
        }
    }

    private static boolean hasNonEmpty(Collection<String> values) {
        if (values == null || values.isEmpty()) {
            return false;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return true;
            }
        }
        return false;
    }
}
