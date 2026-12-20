package com.g2rain.knowledge.controller;

import com.g2rain.common.model.PageData;
import com.g2rain.common.model.PageSelectListDto;
import com.g2rain.common.model.Result;
import com.g2rain.knowledge.api.KnowledgeDomainApi;
import com.g2rain.knowledge.dto.KnowledgeDomainBindDto;
import com.g2rain.knowledge.dto.KnowledgeDomainDto;
import com.g2rain.knowledge.dto.KnowledgeDomainSelectDto;
import com.g2rain.knowledge.dto.KnowledgeDomainUnbindDto;
import com.g2rain.knowledge.service.KnowledgeDomainService;
import com.g2rain.knowledge.vo.KnowledgeDomainBindResultVo;
import com.g2rain.knowledge.vo.KnowledgeDomainVo;
import com.g2rain.web.interceptors.annotations.LoginGuard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/knowledge_domain")
public class KnowledgeDomainController implements KnowledgeDomainApi {

    @Resource(name = "knowledgeDomainServiceImpl")
    private KnowledgeDomainService knowledgeDomainService;

    @Override
    public Result<List<KnowledgeDomainVo>> selectList(KnowledgeDomainSelectDto selectDto) {
        return Result.success(knowledgeDomainService.selectList(selectDto));
    }

    @Override
    public Result<PageData<KnowledgeDomainVo>> selectPage(PageSelectListDto<KnowledgeDomainSelectDto> selectDto) {
        return Result.successPage(knowledgeDomainService.selectPage(selectDto));
    }

    @PostMapping("/save")
    @LoginGuard
    @Operation(summary = "新增或更新业务领域")
    public Result<Long> save(@RequestBody KnowledgeDomainDto dto) {
        return Result.success(knowledgeDomainService.save(dto));
    }

    @DeleteMapping("/{id}")
    @LoginGuard
    @Operation(summary = "删除业务领域")
    public Result<Integer> delete(@Parameter(description = "领域标识") @PathVariable Long id) {
        return Result.success(knowledgeDomainService.delete(id));
    }

    @PostMapping("/bind")
    @LoginGuard
    @Operation(summary = "关联已发布本体", description = "进入本体模式；本体不可达时仍保留绑定并降级增强")
    public Result<KnowledgeDomainBindResultVo> bind(@Valid @RequestBody KnowledgeDomainBindDto dto) {
        return Result.success(knowledgeDomainService.bindOntology(dto));
    }

    @PostMapping("/unbind")
    @LoginGuard
    @Operation(summary = "解绑本体", description = "恢复简单模式并递增 binding_generation")
    public Result<KnowledgeDomainBindResultVo> unbind(@Valid @RequestBody KnowledgeDomainUnbindDto dto) {
        return Result.success(knowledgeDomainService.unbindOntology(dto));
    }
}
