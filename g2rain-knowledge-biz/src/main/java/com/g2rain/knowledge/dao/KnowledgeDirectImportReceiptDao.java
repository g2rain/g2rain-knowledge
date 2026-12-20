package com.g2rain.knowledge.dao;

import com.g2rain.data.isolation.annotations.DataIsolation;
import com.g2rain.knowledge.dao.po.KnowledgeDirectImportReceiptPo;
import com.g2rain.knowledge.dto.KnowledgeDirectImportReceiptSelectDto;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;

@Mapper
@DataIsolation(organIdPropertyName = "organId", organIdColumnName = "organ_id")
public interface KnowledgeDirectImportReceiptDao {

    int insert(KnowledgeDirectImportReceiptPo entity);

    KnowledgeDirectImportReceiptPo selectByKey(@Param("organId") Long organId,
                                               @Param("idempotencyKey") String idempotencyKey);

    int complete(@Param("id") Long id,
                 @Param("version") Integer version,
                 @Param("receiptStatus") String receiptStatus,
                 @Param("resultJson") String resultJson);

    int insertMultiple(List<KnowledgeDirectImportReceiptPo> list);

    int update(KnowledgeDirectImportReceiptPo entity);

    int updateByVersion(KnowledgeDirectImportReceiptPo entity);

    int delete(Long id);

    KnowledgeDirectImportReceiptPo selectById(Long id);

    List<KnowledgeDirectImportReceiptPo> selectList(KnowledgeDirectImportReceiptSelectDto selectDto);
}
