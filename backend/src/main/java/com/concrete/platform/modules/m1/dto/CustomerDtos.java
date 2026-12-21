package com.concrete.platform.modules.m1.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class CustomerDtos {

    private CustomerDtos() {
    }

    public record CustomerVo(
            Long id,
            Long siteId,
            String code,
            String name,
            String contactName,
            String contactPhone,
            String settlementMethod,
            String status,
            String remark,
            Instant createdAt
    ) {
    }

    public record CustomerSaveRequest(
            Long siteId,
            @NotBlank(message = "客户编码不能为空")
            @Size(max = 64, message = "客户编码长度不能超过 64 位")
            String code,
            @NotBlank(message = "客户名称不能为空")
            @Size(max = 128, message = "客户名称长度不能超过 128 位")
            String name,
            @Size(max = 64, message = "联系人长度不能超过 64 位")
            String contactName,
            @Size(max = 32, message = "联系电话长度不能超过 32 位")
            String contactPhone,
            @Size(max = 64, message = "结算方式长度不能超过 64 位")
            String settlementMethod,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record CustomerOption(Long id, String code, String name) {
    }

    public record ConstructionSiteVo(
            Long id,
            Long siteId,
            Long customerId,
            String customerName,
            String code,
            String name,
            String address,
            String contactName,
            String contactPhone,
            String pouringConditions,
            String status,
            String remark,
            Instant createdAt
    ) {
    }

    public record ConstructionSiteSaveRequest(
            @NotNull(message = "所属客户不能为空")
            Long customerId,
            @NotBlank(message = "工地编码不能为空")
            @Size(max = 64, message = "工地编码长度不能超过 64 位")
            String code,
            @NotBlank(message = "工地名称不能为空")
            @Size(max = 128, message = "工地名称长度不能超过 128 位")
            String name,
            @Size(max = 255, message = "工地地址长度不能超过 255 位")
            String address,
            @Size(max = 64, message = "联系人长度不能超过 64 位")
            String contactName,
            @Size(max = 32, message = "联系电话长度不能超过 32 位")
            String contactPhone,
            @Size(max = 2000, message = "浇筑条件长度不能超过 2000 位")
            String pouringConditions,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record ConstructionSiteOption(Long id, Long customerId, String code, String name, String address) {
    }
}
