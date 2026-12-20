package com.g2rain.knowledge.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.id.IdGenerator;
import com.g2rain.common.utils.Moments;
import com.g2rain.knowledge.dao.KnowledgeCategoryDao;
import com.g2rain.knowledge.dao.KnowledgeDomainDao;
import com.g2rain.knowledge.dao.po.KnowledgeCategoryPo;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import com.g2rain.knowledge.dto.KnowledgeCategorySelectDto;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.knowledge.service.KnowledgeDefaultResourceService;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class KnowledgeDefaultResourceServiceImpl implements KnowledgeDefaultResourceService {

    public static final String DEFAULT_DOMAIN_CODE = "DEFAULT";
    public static final String DEFAULT_CATEGORY_CODE = "DEFAULT";

    @Resource
    private KnowledgeDomainDao knowledgeDomainDao;
    @Resource
    private KnowledgeCategoryDao knowledgeCategoryDao;
    @Resource
    private IdGenerator idGenerator;

    @Override
    @Transactional
    public KnowledgeDomainPo ensureDefaultDomain(Long organId) {
        Objects.requireNonNull(organId, "organId");
        KnowledgeDomainPo existing = knowledgeDomainDao.selectDefaultByOrganId(organId);
        if (existing != null) {
            return existing;
        }
        KnowledgeDomainPo created = new KnowledgeDomainPo();
        created.setId(idGenerator.generateId());
        created.setOrganId(organId);
        created.setDomainCode(DEFAULT_DOMAIN_CODE);
        created.setDomainName("默认领域");
        created.setIsDefault(Boolean.TRUE);
        created.setLang("zh-CN");
        created.setBindingGeneration(1L);
        created.setStatus("ACTIVE");
        created.setSortOrder(0);
        created.setCreateTime(Moments.now());
        created.setUpdateTime(created.getCreateTime());
        try {
            knowledgeDomainDao.insert(created);
            return created;
        } catch (DuplicateKeyException duplicate) {
            KnowledgeDomainPo raced = knowledgeDomainDao.selectDefaultByOrganId(organId);
            if (raced != null) {
                return raced;
            }
            throw duplicate;
        }
    }

    @Override
    @Transactional
    public KnowledgeCategoryPo ensureDefaultCategory(Long organId) {
        Objects.requireNonNull(organId, "organId");
        KnowledgeCategoryPo existing = findDefaultCategory(organId);
        if (existing != null) {
            return existing;
        }
        KnowledgeCategoryPo created = new KnowledgeCategoryPo();
        created.setId(idGenerator.generateId());
        created.setOrganId(organId);
        created.setCategoryCode(DEFAULT_CATEGORY_CODE);
        created.setCategoryName("默认分类");
        created.setIsDefault(Boolean.TRUE);
        created.setStatus("ACTIVE");
        created.setSortOrder(0);
        created.setCreateTime(Moments.now());
        created.setUpdateTime(created.getCreateTime());
        try {
            knowledgeCategoryDao.insert(created);
            return created;
        } catch (DuplicateKeyException duplicate) {
            KnowledgeCategoryPo raced = findDefaultCategory(organId);
            if (raced != null) {
                return raced;
            }
            // 用户已占用 DEFAULT 编码时改用系统编码，仍只认 is_default
            created.setId(idGenerator.generateId());
            created.setCategoryCode("SYS_DEFAULT");
            knowledgeCategoryDao.insert(created);
            return created;
        }
    }

    @Override
    public void assertMutableCategory(KnowledgeCategoryPo category) {
        if (category != null && Boolean.TRUE.equals(category.getIsDefault())) {
            throw new BusinessException(KnowledgeErrorCode.DEFAULT_RESOURCE_IMMUTABLE);
        }
    }

    @Override
    public void assertMutableDomain(KnowledgeDomainPo domain) {
        if (domain != null && Boolean.TRUE.equals(domain.getIsDefault())) {
            throw new BusinessException(KnowledgeErrorCode.DEFAULT_RESOURCE_IMMUTABLE);
        }
    }

    private KnowledgeCategoryPo findDefaultCategory(Long organId) {
        KnowledgeCategorySelectDto query = new KnowledgeCategorySelectDto();
        query.setOrganId(organId);
        List<KnowledgeCategoryPo> rows = knowledgeCategoryDao.selectList(query);
        if (rows == null) {
            return null;
        }
        return rows.stream()
            .filter(row -> Boolean.TRUE.equals(row.getIsDefault()))
            .findFirst()
            .orElse(null);
    }
}
