package com.g2rain.knowledge.controller;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.model.PageData;
import com.g2rain.common.model.PageSelectListDto;
import com.g2rain.common.model.Result;
import com.g2rain.knowledge.api.KnowledgeTagApi;
import com.g2rain.knowledge.dto.KnowledgeTagDto;
import com.g2rain.knowledge.dto.KnowledgeTagSelectDto;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.knowledge.vo.KnowledgeTagVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import com.g2rain.web.interceptors.annotations.LoginGuard;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * RQ-009：标签管理接口已下线，所有操作明确拒绝。
 */
@RestController
@RequestMapping("/knowledge_tag")
public class KnowledgeTagController implements KnowledgeTagApi {

    @Override
    public Result<List<KnowledgeTagVo>> selectList(KnowledgeTagSelectDto selectDto) {
        throw removed();
    }

    @Override
    public Result<PageData<KnowledgeTagVo>> selectPage(PageSelectListDto<KnowledgeTagSelectDto> selectDto) {
        throw removed();
    }

    @PostMapping("/save")
    @LoginGuard
    @Operation(summary = "标签接口已下线", description = "RQ-009 移除人工标签")
    public Result<Long> save(@RequestBody KnowledgeTagDto dto) {
        throw removed();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "标签接口已下线", description = "RQ-009 移除人工标签")
    public Result<Integer> delete(@Parameter(description = "知识标签字典表标识") @PathVariable Long id) {
        throw removed();
    }

    private static BusinessException removed() {
        return new BusinessException(KnowledgeErrorCode.TAG_API_REMOVED);
    }
}