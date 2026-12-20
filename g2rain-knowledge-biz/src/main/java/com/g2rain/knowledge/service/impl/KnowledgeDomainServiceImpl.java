package com.g2rain.knowledge.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.SystemErrorCode;
import com.g2rain.common.id.IdGenerator;
import com.g2rain.common.model.PageData;
import com.g2rain.common.model.PageSelectListDto;
import com.g2rain.common.utils.Asserts;
import com.g2rain.common.utils.Moments;
import com.g2rain.common.validation.Validations;
import com.g2rain.knowledge.client.ontology.OntologyAvailability;
import com.g2rain.knowledge.client.ontology.OntologySemanticClient;
import com.g2rain.knowledge.converter.KnowledgeDomainConverter;
import com.g2rain.knowledge.dao.KnowledgeDomainDao;
import com.g2rain.knowledge.dao.KnowledgeItemDao;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import com.g2rain.knowledge.dto.KnowledgeDomainBindDto;
import com.g2rain.knowledge.dto.KnowledgeDomainDto;
import com.g2rain.knowledge.dto.KnowledgeDomainSelectDto;
import com.g2rain.knowledge.dto.KnowledgeDomainUnbindDto;
import com.g2rain.knowledge.dto.KnowledgeItemSelectDto;
import com.g2rain.knowledge.enums.KnowledgeEnablementStatus;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.knowledge.service.KnowledgeAccessService;
import com.g2rain.knowledge.service.KnowledgeDefaultResourceService;
import com.g2rain.knowledge.service.KnowledgeDomainService;
import com.g2rain.knowledge.vo.KnowledgeDomainBindResultVo;
import com.g2rain.knowledge.vo.KnowledgeDomainVo;
import com.g2rain.mybatis.pagination.PageContext;
import com.g2rain.mybatis.pagination.model.Page;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service(value = "knowledgeDomainServiceImpl")
public class KnowledgeDomainServiceImpl implements KnowledgeDomainService {

    @Resource(name = "knowledgeDomainDao")
    private KnowledgeDomainDao knowledgeDomainDao;
    @Resource
    private KnowledgeItemDao knowledgeItemDao;
    @Resource
    private KnowledgeAccessService knowledgeAccessService;
    @Resource
    private KnowledgeDefaultResourceService knowledgeDefaultResourceService;
    @Resource
    private OntologySemanticClient ontologySemanticClient;

    private IdGenerator idGenerator;

    @Qualifier("idGenerator")
    @Autowired(required = false)
    public void setIdGenerator(IdGenerator idGenerator) {
        this.idGenerator = idGenerator;
    }

    @Override
    public List<KnowledgeDomainVo> selectList(KnowledgeDomainSelectDto selectDto) {
        return knowledgeDomainDao.selectList(selectDto).stream()
            .map(KnowledgeDomainConverter.INSTANCE::po2vo)
            .toList();
    }

    @Override
    public PageData<KnowledgeDomainVo> selectPage(PageSelectListDto<KnowledgeDomainSelectDto> selectDto) {
        Page<KnowledgeDomainPo> page = PageContext.of(selectDto.getPageNum(), selectDto.getPageSize(), () -> {
            knowledgeDomainDao.selectList(selectDto.getQuery());
        });
        List<KnowledgeDomainVo> result = page.getResult().stream()
            .map(KnowledgeDomainConverter.INSTANCE::po2vo)
            .toList();
        return PageData.of(page.getPageNum(), page.getPageSize(), page.getTotal(), result);
    }

    @Override
    @Transactional
    public Long save(KnowledgeDomainDto dto) {
        Long organId = knowledgeAccessService.requireOrganId();
        Long id = dto.getId();
        boolean creating = Objects.isNull(id) || id == 0;

        if (creating) {
            dto.setOrganId(organId);
            if (isBlank(dto.getStatus())) {
                dto.setStatus(KnowledgeEnablementStatus.ACTIVE.name());
            }
            if (Objects.isNull(dto.getSortOrder())) {
                dto.setSortOrder(0);
            }
            if (isBlank(dto.getLang())) {
                dto.setLang("zh-CN");
            }
            Validations.validateSave(dto);
            KnowledgeDomainPo entity = KnowledgeDomainConverter.INSTANCE.dto2po(dto);
            entity.setId(idGenerator.generateId());
            entity.setOrganId(organId);
            entity.setIsDefault(Boolean.FALSE);
            entity.setBindingGeneration(1L);
            LocalDateTime now = Moments.now();
            entity.setCreateTime(now);
            entity.setUpdateTime(now);
            entity.setCreateUserId(knowledgeAccessService.currentUserId());
            Asserts.greaterThan(knowledgeDomainDao.insert(entity), 0, SystemErrorCode.CREATE_DATA_ERROR);
            return entity.getId();
        }

        KnowledgeDomainPo existing = knowledgeDomainDao.selectById(id);
        Asserts.isTrue(Objects.nonNull(existing), SystemErrorCode.DATA_NOT_EXISTS, id);
        knowledgeAccessService.assertSameOrgan(existing.getOrganId());
        knowledgeDefaultResourceService.assertMutableDomain(existing);
        Validations.validateSave(dto);

        KnowledgeDomainPo entity = KnowledgeDomainConverter.INSTANCE.dto2po(dto);
        entity.setId(existing.getId());
        entity.setOrganId(existing.getOrganId());
        entity.setIsDefault(existing.getIsDefault());
        entity.setOntologyCode(existing.getOntologyCode());
        entity.setOntologyOrganId(existing.getOntologyOrganId());
        entity.setBindingGeneration(existing.getBindingGeneration());
        entity.setCreateTime(existing.getCreateTime());
        entity.setCreateUserId(existing.getCreateUserId());
        entity.setUpdateTime(Moments.now());
        if (Objects.isNull(entity.getStatus())) {
            entity.setStatus(existing.getStatus());
        }
        if (Objects.isNull(entity.getSortOrder())) {
            entity.setSortOrder(existing.getSortOrder());
        }
        if (isBlank(entity.getLang())) {
            entity.setLang(existing.getLang());
        }
        if ("INACTIVE".equalsIgnoreCase(entity.getStatus()) && Boolean.TRUE.equals(existing.getIsDefault())) {
            throw new BusinessException(KnowledgeErrorCode.DEFAULT_RESOURCE_IMMUTABLE);
        }
        Asserts.greaterThan(knowledgeDomainDao.update(entity), 0, SystemErrorCode.UPDATE_DATA_ERROR, id);
        return entity.getId();
    }

    @Override
    @Transactional
    public int delete(Long id) {
        KnowledgeDomainPo existing = knowledgeDomainDao.selectById(id);
        Asserts.isTrue(Objects.nonNull(existing), SystemErrorCode.DATA_NOT_EXISTS, id);
        knowledgeAccessService.assertSameOrgan(existing.getOrganId());
        knowledgeDefaultResourceService.assertMutableDomain(existing);
        KnowledgeItemSelectDto query = new KnowledgeItemSelectDto();
        query.setOrganId(existing.getOrganId());
        query.setDomainId(existing.getId());
        if (!knowledgeItemDao.selectList(query).isEmpty()) {
            throw new BusinessException(KnowledgeErrorCode.DOMAIN_HAS_ITEMS);
        }
        return knowledgeDomainDao.delete(id);
    }

    @Override
    @Transactional
    public KnowledgeDomainBindResultVo bindOntology(KnowledgeDomainBindDto dto) {
        if (dto == null || isBlank(dto.getOntologyCode())) {
            throw new BusinessException(KnowledgeErrorCode.DOMAIN_BIND_REQUIRED);
        }
        KnowledgeDomainPo existing = requireDomain(dto.getDomainId(), dto.getExpectedVersion());
        Long ontologyOrganId = dto.getOntologyOrganId() == null
            ? knowledgeAccessService.requireOrganId()
            : dto.getOntologyOrganId();
        String lang = isBlank(dto.getLang()) ? defaultLang(existing) : dto.getLang().trim();

        OntologyAvailability availability = ontologySemanticClient.checkAvailable(
            ontologyOrganId, dto.getOntologyCode().trim(), lang);

        KnowledgeDomainPo update = new KnowledgeDomainPo();
        update.setId(existing.getId());
        update.setVersion(existing.getVersion());
        update.setOntologyCode(dto.getOntologyCode().trim());
        update.setOntologyOrganId(ontologyOrganId);
        update.setLang(lang);
        update.setBindingGeneration(safeGeneration(existing) + 1L);
        update.setUpdateTime(Moments.now());
        if (knowledgeDomainDao.updateByVersion(update) != 1) {
            throw new BusinessException(KnowledgeErrorCode.DOMAIN_VERSION_CONFLICT);
        }

        KnowledgeDomainBindResultVo result = new KnowledgeDomainBindResultVo();
        result.setDomainId(existing.getId());
        result.setBindingGeneration(update.getBindingGeneration());
        result.setOntologyCode(update.getOntologyCode());
        result.setOntologyOrganId(update.getOntologyOrganId());
        result.setLang(update.getLang());
        result.setOntologyAvailable(availability.available());
        result.setAvailabilityMessage(availability.message());
        return result;
    }

    @Override
    @Transactional
    public KnowledgeDomainBindResultVo unbindOntology(KnowledgeDomainUnbindDto dto) {
        KnowledgeDomainPo existing = requireDomain(dto.getDomainId(), dto.getExpectedVersion());
        KnowledgeDomainPo update = new KnowledgeDomainPo();
        update.setId(existing.getId());
        update.setVersion(existing.getVersion());
        update.setLang(existing.getLang());
        update.setUpdateTime(Moments.now());
        if (knowledgeDomainDao.unbindOntology(update) != 1) {
            throw new BusinessException(KnowledgeErrorCode.DOMAIN_VERSION_CONFLICT);
        }
        KnowledgeDomainPo refreshed = knowledgeDomainDao.selectById(existing.getId());
        KnowledgeDomainBindResultVo result = new KnowledgeDomainBindResultVo();
        result.setDomainId(existing.getId());
        result.setBindingGeneration(refreshed == null ? safeGeneration(existing) + 1L : refreshed.getBindingGeneration());
        result.setOntologyCode(null);
        result.setOntologyOrganId(null);
        result.setLang(existing.getLang());
        result.setOntologyAvailable(false);
        result.setAvailabilityMessage("UNBOUND");
        return result;
    }

    private KnowledgeDomainPo requireDomain(Long domainId, Integer expectedVersion) {
        KnowledgeDomainPo existing = knowledgeDomainDao.selectById(domainId);
        Asserts.isTrue(Objects.nonNull(existing), SystemErrorCode.DATA_NOT_EXISTS, domainId);
        knowledgeAccessService.assertSameOrgan(existing.getOrganId());
        if (expectedVersion == null || !Objects.equals(existing.getVersion(), expectedVersion)) {
            throw new BusinessException(KnowledgeErrorCode.DOMAIN_VERSION_CONFLICT);
        }
        if (!"ACTIVE".equalsIgnoreCase(existing.getStatus())) {
            throw new BusinessException(KnowledgeErrorCode.DOMAIN_NOT_AVAILABLE);
        }
        return existing;
    }

    private static long safeGeneration(KnowledgeDomainPo domain) {
        return domain.getBindingGeneration() == null ? 0L : domain.getBindingGeneration();
    }

    private static String defaultLang(KnowledgeDomainPo domain) {
        return isBlank(domain.getLang()) ? "zh-CN" : domain.getLang();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
