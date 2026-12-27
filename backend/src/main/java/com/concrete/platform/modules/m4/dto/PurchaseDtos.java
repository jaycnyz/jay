package com.concrete.platform.modules.m4.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class PurchaseDtos {

    private PurchaseDtos() {
    }

    public record PurchaseSaveRequest(
            @NotNull(message = "供应商不能为空")
            Long supplierId,
            @NotNull(message = "材料不能为空")
            Long materialId,
            @NotNull(message = "采购数量不能为空")
            @DecimalMin(value = "0.001", message = "采购数量必须大于 0")
            @Digits(integer = 11, fraction = 3, message = "采购数量最多 11 位整数、3 位小数")
            BigDecimal quantity,
            @NotNull(message = "采购单价不能为空")
            @DecimalMin(value = "0", message = "采购单价不能为负数")
            @Digits(integer = 12, fraction = 2, message = "采购单价最多 12 位整数、2 位小数")
            BigDecimal unitPrice,
            @NotNull(message = "下单日期不能为空")
            LocalDate orderDate,
            LocalDate expectedDate,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record PurchaseVo(
            Long id,
            Long siteId,
            String orderNo,
            Long supplierId,
            String supplierName,
            Long materialId,
            String materialName,
            String materialUnit,
            BigDecimal quantity,
            BigDecimal unitPrice,
            LocalDate orderDate,
            LocalDate expectedDate,
            String status,
            String remark,
            Instant createdAt
    ) {
    }

    public record AppointmentCreateRequest(
            @NotNull(message = "采购订单不能为空")
            Long purchaseOrderId,
            @NotNull(message = "预约到货时间不能为空")
            Instant appointmentTime,
            @Size(max = 32, message = "车号长度不能超过 32 位")
            String vehicleNo,
            @Size(max = 64, message = "司机姓名长度不能超过 64 位")
            String driverName,
            @Size(max = 32, message = "司机电话长度不能超过 32 位")
            String driverPhone,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record AppointmentVo(
            Long id,
            Long siteId,
            String appointmentNo,
            Long purchaseOrderId,
            String orderNo,
            Long supplierId,
            String supplierName,
            Long materialId,
            String materialName,
            Instant appointmentTime,
            String vehicleNo,
            String driverName,
            String driverPhone,
            String status,
            String remark,
            Instant createdAt
    ) {
    }
}
