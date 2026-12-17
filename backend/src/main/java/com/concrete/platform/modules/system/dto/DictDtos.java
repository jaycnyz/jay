package com.concrete.platform.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class DictDtos {

    private DictDtos() {
    }

    public record DictTypeVo(
            Long id,
            String code,
            String name,
            String status,
            String remark,
            Instant createdAt
    ) {
    }

    public record DictTypeSaveRequest(
            @NotBlank(message = "字典类型编码不能为空")
            @Size(max = 64, message = "字典类型编码长度不能超过 64 位")
            String code,
            @NotBlank(message = "字典类型名称不能为空")
            @Size(max = 128, message = "字典类型名称长度不能超过 128 位")
            String name,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record DictItemVo(
            Long id,
            Long dictTypeId,
            String label,
            String value,
            Integer sortOrder,
            String status,
            String remark
    ) {
    }

    public record DictItemSaveRequest(
            @NotBlank(message = "字典项标签不能为空")
            @Size(max = 128, message = "字典项标签长度不能超过 128 位")
            String label,
            @NotBlank(message = "字典项值不能为空")
            @Size(max = 64, message = "字典项值长度不能超过 64 位")
            String value,
            Integer sortOrder,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }
}
