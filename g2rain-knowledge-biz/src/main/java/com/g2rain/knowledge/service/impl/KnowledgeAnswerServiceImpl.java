package com.g2rain.knowledge.service.impl;

import com.g2rain.knowledge.client.KnowledgeDependencyException;
import com.g2rain.knowledge.client.model.KnowledgeChatClient;
import com.g2rain.knowledge.dao.KnowledgeAnswerTemplateDao;
import com.g2rain.knowledge.dao.po.KnowledgeAnswerTemplatePo;
import com.g2rain.knowledge.dto.KnowledgeAnswerDto;
import com.g2rain.knowledge.dto.KnowledgeAnswerTemplateSelectDto;
import com.g2rain.knowledge.enums.KnowledgeEnablementStatus;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.common.exception.BusinessException;
import com.g2rain.knowledge.service.KnowledgeAccessService;
import com.g2rain.knowledge.service.KnowledgeAnswerService;
import com.g2rain.knowledge.service.KnowledgeRetrieveService;
import com.g2rain.knowledge.vo.KnowledgeAnswerVo;
import com.g2rain.knowledge.vo.KnowledgeEvidenceVo;
import com.g2rain.knowledge.vo.KnowledgeRetrieveVo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class KnowledgeAnswerServiceImpl implements KnowledgeAnswerService {
    private static final String NO_EVIDENCE_ANSWER = "未找到能够确认该问题的已发布知识。";
    private static final String TAG_SOURCES = "sources";
    private static final String TAG_SOURCE = "source";
    private static final String TAG_CITATION = "citation";
    private static final String TAG_CONTENT = "content";
    private static final String TAG_QUESTION = "question";
    static final String ANSWER_TASK =
        "只依据 <sources> 回答 <question>，引用时写来源编号，如 [1]；<sources> 不足以回答时直接说明，不补充其中没有的内容。";
    private static final Set<String> CHAT_DEPENDENCY_CODES = Set.of(
        KnowledgeErrorCode.ANSWER_NOT_CONFIGURED.code(),
        KnowledgeErrorCode.ANSWER_OPERATION_FAILED.code(),
        KnowledgeErrorCode.ANSWER_INVALID_RESPONSE.code()
    );

    @Resource private KnowledgeRetrieveService knowledgeRetrieveService;
    @Resource private KnowledgeChatClient knowledgeChatClient;
    @Resource private KnowledgeAnswerTemplateDao knowledgeAnswerTemplateDao;
    @Resource private KnowledgeAccessService knowledgeAccessService;

    @Override
    public KnowledgeAnswerVo answer(KnowledgeAnswerDto dto) {
        KnowledgeRetrieveVo retrieved = knowledgeRetrieveService.retrieve(dto);
        KnowledgeAnswerVo result = new KnowledgeAnswerVo();
        result.setAnswerable(retrieved.isAnswerable());
        result.setTraceId(retrieved.getTraceId());
        result.setReasonCode(retrieved.getReasonCode());
        result.setSources(retrieved.getSources());
        if (!retrieved.isAnswerable()) {
            result.setAnswer(NO_EVIDENCE_ANSWER);
            return result;
        }
        KnowledgeAnswerTemplatePo template = template(dto.getTemplateCode());
        result.setAnswer(complete(template.getSystemPrompt(), prompt(dto.getQuery().trim(), retrieved)));
        return result;
    }

    private String complete(String systemPrompt, String userPrompt) {
        try {
            return knowledgeChatClient.complete(systemPrompt, userPrompt);
        } catch (BusinessException exception) {
            if (!CHAT_DEPENDENCY_CODES.contains(exception.getErrorCode())) {
                throw exception;
            }
            throw new KnowledgeDependencyException("chat", chatError(exception.getErrorCode()), exception);
        }
    }

    private static KnowledgeErrorCode chatError(String code) {
        for (KnowledgeErrorCode value : KnowledgeErrorCode.values()) {
            if (value.code().equals(code)) {
                return value;
            }
        }
        return KnowledgeErrorCode.ANSWER_OPERATION_FAILED;
    }

    private KnowledgeAnswerTemplatePo template(String templateCode) {
        KnowledgeAnswerTemplateSelectDto query = new KnowledgeAnswerTemplateSelectDto();
        query.setOrganId(knowledgeAccessService.requireOrganId());
        query.setTemplateCode(templateCode == null || templateCode.isBlank() ? "DEFAULT" : templateCode.trim());
        query.setStatus(KnowledgeEnablementStatus.ACTIVE.name());
        List<KnowledgeAnswerTemplatePo> templates = knowledgeAnswerTemplateDao.selectList(query);
        if (templates.size() != 1 || templates.getFirst().getSystemPrompt() == null || templates.getFirst().getSystemPrompt().isBlank()) {
            throw new BusinessException(KnowledgeErrorCode.ANSWER_TEMPLATE_NOT_AVAILABLE);
        }
        return templates.getFirst();
    }

    private String prompt(String question, KnowledgeRetrieveVo retrieved) {
        List<KnowledgeEvidenceVo> sources = retrieved.getSources();
        StringBuilder body = new StringBuilder();
        body.append('<').append(TAG_SOURCES).append('>').append('\n');
        for (int i = 0, j = sources.size(); i < j; i++) {
            body.append(source(i + 1, sources.get(i))).append('\n');
        }
        body.append("</").append(TAG_SOURCES).append('>').append('\n');
        body.append('<').append(TAG_QUESTION).append('>').append('\n');
        body.append(question).append('\n');
        body.append("</").append(TAG_QUESTION).append('>').append('\n');
        body.append('\n');
        body.append(ANSWER_TASK);
        return body.toString();
    }

    private String source(int number, KnowledgeEvidenceVo source) {
        return "<" + TAG_SOURCE + " index=\"" + number + "\">\n"
            + "<" + TAG_CITATION + ">" + source.getCitation() + "</" + TAG_CITATION + ">\n"
            + "<" + TAG_CONTENT + ">\n"
            + source.getContent() + "\n"
            + "</" + TAG_CONTENT + ">\n"
            + "</" + TAG_SOURCE + ">";
    }
}
