package com.g2rain.knowledge.dao;

import com.g2rain.data.isolation.annotations.DataIsolation;
import com.g2rain.knowledge.dao.po.KnowledgeAnnotationBatchPo;
import com.g2rain.knowledge.dto.KnowledgeAnnotationBatchSelectDto;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
@DataIsolation(organIdPropertyName = "organId", organIdColumnName = "organ_id")
public interface KnowledgeAnnotationBatchDao {

    int insert(KnowledgeAnnotationBatchPo entity);

    int updateByVersion(KnowledgeAnnotationBatchPo entity);

    KnowledgeAnnotationBatchPo selectById(Long id);

    List<KnowledgeAnnotationBatchPo> selectList(KnowledgeAnnotationBatchSelectDto selectDto);

    int insertMultiple(List<KnowledgeAnnotationBatchPo> list);

    int update(KnowledgeAnnotationBatchPo entity);

    int delete(Long id);
}
