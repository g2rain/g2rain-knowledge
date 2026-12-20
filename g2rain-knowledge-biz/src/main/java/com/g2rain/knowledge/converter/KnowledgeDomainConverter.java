package com.g2rain.knowledge.converter;

import com.g2rain.common.converter.CommonConverter;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import com.g2rain.knowledge.dto.KnowledgeDomainDto;
import com.g2rain.knowledge.vo.KnowledgeDomainVo;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.factory.Mappers;

@Mapper(uses = CommonConverter.class)
public interface KnowledgeDomainConverter {

    KnowledgeDomainConverter INSTANCE = Mappers.getMapper(KnowledgeDomainConverter.class);

    @Mapping(target = "createTime", source = "createTime", qualifiedByName = "localDateTimeToString")
    @Mapping(target = "updateTime", source = "updateTime", qualifiedByName = "localDateTimeToString")
    @Mapping(target = "retrievalMode", ignore = true)
    KnowledgeDomainVo po2vo(KnowledgeDomainPo po);

    @Mapping(target = "version", ignore = true)
    @Mapping(target = "deleteFlag", ignore = true)
    @Mapping(target = "isDefault", ignore = true)
    @Mapping(target = "ontologyCode", ignore = true)
    @Mapping(target = "ontologyOrganId", ignore = true)
    @Mapping(target = "bindingGeneration", ignore = true)
    @Mapping(target = "createUserId", ignore = true)
    @Mapping(target = "createTime", source = "createTime", qualifiedByName = "stringToLocalDateTime")
    @Mapping(target = "updateTime", source = "updateTime", qualifiedByName = "stringToLocalDateTime")
    KnowledgeDomainPo dto2po(KnowledgeDomainDto dto);

    @AfterMapping
    default void fillMode(KnowledgeDomainPo po, @MappingTarget KnowledgeDomainVo vo) {
        if (vo == null) {
            return;
        }
        boolean ontology = po != null && po.getOntologyCode() != null && !po.getOntologyCode().isBlank();
        vo.setRetrievalMode(ontology ? "ONTOLOGY" : "SIMPLE");
    }
}
