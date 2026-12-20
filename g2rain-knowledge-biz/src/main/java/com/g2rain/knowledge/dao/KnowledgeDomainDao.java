package com.g2rain.knowledge.dao;

import com.g2rain.data.isolation.annotations.DataIsolation;
import com.g2rain.data.isolation.annotations.IgnoreIsolation;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import com.g2rain.knowledge.dto.KnowledgeDomainSelectDto;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
@DataIsolation(organIdPropertyName = "organId", organIdColumnName = "organ_id")
public interface KnowledgeDomainDao {

    int insert(KnowledgeDomainPo entity);

    int update(KnowledgeDomainPo entity);

    int updateByVersion(KnowledgeDomainPo entity);

    int delete(Long id);

    KnowledgeDomainPo selectById(Long id);

    List<KnowledgeDomainPo> selectList(KnowledgeDomainSelectDto selectDto);

    @IgnoreIsolation
    int insertWithoutIsolation(KnowledgeDomainPo entity);

    @IgnoreIsolation
    KnowledgeDomainPo selectByIdWithoutIsolation(Long id);

    @IgnoreIsolation
    List<KnowledgeDomainPo> selectListWithoutIsolation(KnowledgeDomainSelectDto selectDto);

    KnowledgeDomainPo selectDefaultByOrganId(@Param("organId") Long organId);

    /** 解绑本体并递增 binding_generation；可清空 ontology 字段。 */
    int unbindOntology(KnowledgeDomainPo entity);

    int insertMultiple(List<KnowledgeDomainPo> list);
}
