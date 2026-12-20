package com.g2rain.knowledge.api;

import com.g2rain.common.model.PageData;
import com.g2rain.common.model.PageSelectListDto;
import com.g2rain.common.model.Result;
import com.g2rain.knowledge.dto.KnowledgeDomainSelectDto;
import com.g2rain.knowledge.vo.KnowledgeDomainVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Tag(name = "业务领域", description = "知识业务领域与本体绑定")
public interface KnowledgeDomainApi {

    @GetMapping("/list")
    @Operation(summary = "查询业务领域列表")
    Result<List<KnowledgeDomainVo>> selectList(KnowledgeDomainSelectDto selectDto);

    @GetMapping("/page")
    @Operation(summary = "分页查询业务领域")
    Result<PageData<KnowledgeDomainVo>> selectPage(PageSelectListDto<KnowledgeDomainSelectDto> selectDto);
}
