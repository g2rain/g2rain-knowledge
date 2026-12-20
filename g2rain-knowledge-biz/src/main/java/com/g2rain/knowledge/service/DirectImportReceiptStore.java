package com.g2rain.knowledge.service;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.id.IdGenerator;
import com.g2rain.common.json.JsonCodec;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.common.utils.Moments;
import com.g2rain.knowledge.dao.KnowledgeDirectImportReceiptDao;
import com.g2rain.knowledge.dao.po.KnowledgeDirectImportReceiptPo;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.knowledge.vo.KnowledgeImportResultVo;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 直接导入幂等回执：以 MySQL 唯一键领取请求，成功后再写入结果。
 */
@Component
public class DirectImportReceiptStore {

    private static final JsonCodec JSON = JsonCodecFactory.instance();
    private static final String CLAIMED = "CLAIMED";
    private static final String COMPLETED = "COMPLETED";
    private static final String FAILED = "FAILED";

    @Resource
    private KnowledgeDirectImportReceiptDao knowledgeDirectImportReceiptDao;

    private IdGenerator idGenerator;

    @Qualifier("idGenerator")
    @Autowired(required = false)
    public void setIdGenerator(IdGenerator idGenerator) {
        this.idGenerator = idGenerator;
    }

    public KnowledgeImportResultVo find(Long organId, String idempotencyKey) {
        KnowledgeDirectImportReceiptPo row = knowledgeDirectImportReceiptDao.selectByKey(organId, trim(idempotencyKey));
        if (row == null || row.getResultJson() == null || row.getResultJson().isBlank()) {
            return null;
        }
        if (CLAIMED.equalsIgnoreCase(row.getReceiptStatus())) {
            return null;
        }
        return JSON.str2obj(row.getResultJson(), KnowledgeImportResultVo.class);
    }

    /**
     * 尝试领取幂等键。返回已有完成回执时抛出 {@link ClaimRejected} 由调用方直接返回；
     * 并发冲突时同样返回既有完成结果或拒绝重复执行。
     */
    @Transactional
    public Claim claim(Long organId, String idempotencyKey) {
        String key = trim(idempotencyKey);
        KnowledgeDirectImportReceiptPo existing = knowledgeDirectImportReceiptDao.selectByKey(organId, key);
        if (existing != null) {
            return fromExisting(existing);
        }
        KnowledgeDirectImportReceiptPo row = new KnowledgeDirectImportReceiptPo();
        row.setId(idGenerator.generateId());
        row.setOrganId(organId);
        row.setIdempotencyKey(key);
        row.setReceiptStatus(CLAIMED);
        row.setCreateTime(Moments.now());
        row.setUpdateTime(row.getCreateTime());
        try {
            knowledgeDirectImportReceiptDao.insert(row);
            return Claim.acquired(row.getId(), row.getVersion() == null ? 0 : row.getVersion());
        } catch (DuplicateKeyException duplicate) {
            KnowledgeDirectImportReceiptPo raced = knowledgeDirectImportReceiptDao.selectByKey(organId, key);
            if (raced == null) {
                throw duplicate;
            }
            return fromExisting(raced);
        }
    }

    @Transactional
    public void complete(Long receiptId, Integer version, KnowledgeImportResultVo result) {
        String status = result != null && result.getFailedCount() > 0 ? FAILED : COMPLETED;
        String json = JSON.obj2str(result);
        int rows = knowledgeDirectImportReceiptDao.complete(receiptId, version, status, json);
        if (rows != 1) {
            throw new BusinessException(KnowledgeErrorCode.IMPORT_IDEMPOTENCY_REQUIRED);
        }
    }

    /** 兼容旧测试：直接写入完成回执。 */
    public void put(Long organId, String idempotencyKey, KnowledgeImportResultVo result) {
        Claim claim = claim(organId, idempotencyKey);
        if (claim.acquired()) {
            complete(claim.receiptId(), claim.version(), result);
        }
    }

    private static Claim fromExisting(KnowledgeDirectImportReceiptPo existing) {
        if (CLAIMED.equalsIgnoreCase(existing.getReceiptStatus())) {
            throw new BusinessException(KnowledgeErrorCode.IMPORT_IDEMPOTENCY_REQUIRED);
        }
        KnowledgeImportResultVo cached = existing.getResultJson() == null || existing.getResultJson().isBlank()
            ? null
            : JSON.str2obj(existing.getResultJson(), KnowledgeImportResultVo.class);
        return Claim.replay(cached);
    }

    private static String trim(String idempotencyKey) {
        return idempotencyKey == null ? "" : idempotencyKey.trim();
    }

    public record Claim(boolean acquired, Long receiptId, Integer version, KnowledgeImportResultVo replay) {
        static Claim acquired(Long receiptId, Integer version) {
            return new Claim(true, receiptId, version, null);
        }

        static Claim replay(KnowledgeImportResultVo result) {
            return new Claim(false, null, null, result);
        }
    }
}
