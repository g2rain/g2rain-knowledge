package com.g2rain.knowledge.service;

import com.g2rain.knowledge.dto.KnowledgeSearchDto;
import com.g2rain.knowledge.vo.KnowledgeSearchVo;

public interface KnowledgeSearchService {
    KnowledgeSearchVo search(KnowledgeSearchDto dto);
}
