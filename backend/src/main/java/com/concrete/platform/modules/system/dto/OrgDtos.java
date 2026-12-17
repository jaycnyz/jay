package com.concrete.platform.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class OrgDtos {

    private OrgDtos() {
    }

    public record OrgNode(
            Long id,
            Long parentId,
            String code,
            String name,
            String orgType,
            Integer sortOrder,
            String status,
            String remark,
            List<OrgNode> children
    ) {
    }

    public record OrgOption(Long id, Long parentId, String code, String name, String orgType) {
    }

    public record OrgSaveRequest(
            Long parentId,
            @NotBlank(message = "组织编码不能为空")
            @Size(max = 64, message = "组织编码长度不能超过 64 位")
            String code,
            @NotBlank(message = "组织名称不能为空")
            @Size(max = 128, message = "组织名称长度不能超过 128 位")
            String name,
            @NotBlank(message = "组织类型不能为空")
            String orgType,
            Integer sortOrder,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }
}
