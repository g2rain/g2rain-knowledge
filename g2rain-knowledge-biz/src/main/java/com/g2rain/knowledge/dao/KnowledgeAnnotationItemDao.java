package com.g2rain.knowledge.dao;

import com.g2rain.data.isolation.annotations.DataIsolation;
import com.g2rain.knowledge.dao.po.KnowledgeAnnotationItemPo;
import com.g2rain.knowledge.dto.KnowledgeAnnotationItemSelectDto;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
@DataIsolation(organIdPropertyName = "organId", organIdColumnName = "organ_id")
public interface KnowledgeAnnotationItemDao {

    int insert(KnowledgeAnnotationItemPo entity);

    int insertBatch(@Param("items") List<KnowledgeAnnotationItemPo> items);

    int insertMultiple(List<KnowledgeAnnotationItemPo> list);

    int update(KnowledgeAnnotationItemPo entity);

    int updateByVersion(KnowledgeAnnotationItemPo entity);

    int delete(Long id);

    KnowledgeAnnotationItemPo selectById(Long id);

    List<KnowledgeAnnotationItemPo> selectList(KnowledgeAnnotationItemSelectDto selectDto);
}
