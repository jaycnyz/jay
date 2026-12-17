package com.concrete.platform.modules.system.dto;

import java.util.List;

public final class PermissionDtos {

    private PermissionDtos() {
    }

    public record PermissionVo(
            Long id,
            Long parentId,
            String code,
            String name,
            String type,
            String path,
            String component,
            String icon,
            Integer sortOrder,
            String status,
            List<PermissionVo> children
    ) {
    }

    public record MenuNode(
            Long id,
            Long parentId,
            String code,
            String name,
            String type,
            String path,
            String component,
            String icon,
            Integer sortOrder,
            List<MenuNode> children
    ) {
    }
}
