package com.g2rain.knowledge.service;

import com.g2rain.common.model.PageData;
import com.g2rain.common.model.PageSelectListDto;
import com.g2rain.knowledge.dto.KnowledgeDomainBindDto;
import com.g2rain.knowledge.dto.KnowledgeDomainDto;
import com.g2rain.knowledge.dto.KnowledgeDomainSelectDto;
import com.g2rain.knowledge.dto.KnowledgeDomainUnbindDto;
import com.g2rain.knowledge.vo.KnowledgeDomainBindResultVo;
import com.g2rain.knowledge.vo.KnowledgeDomainVo;

import java.util.List;

public interface KnowledgeDomainService {

    List<KnowledgeDomainVo> selectList(KnowledgeDomainSelectDto selectDto);

    PageData<KnowledgeDomainVo> selectPage(PageSelectListDto<KnowledgeDomainSelectDto> selectDto);

    Long save(KnowledgeDomainDto dto);

    int delete(Long id);

    KnowledgeDomainBindResultVo bindOntology(KnowledgeDomainBindDto dto);

    KnowledgeDomainBindResultVo unbindOntology(KnowledgeDomainUnbindDto dto);
}
