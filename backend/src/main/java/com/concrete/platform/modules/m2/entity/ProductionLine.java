package com.concrete.platform.modules.m2.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "biz_production_line")
public class ProductionLine extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(name = "line_type", nullable = false)
    private String lineType = "STIRRING_LINE";

    @Column(name = "capacity_unit", nullable = false)
    private String capacityUnit = "VOLUME";

    @Column(name = "daily_capacity", nullable = false)
    private BigDecimal dailyCapacity = new BigDecimal("500");

    @Column(name = "truck_volume", nullable = false)
    private BigDecimal truckVolume = new BigDecimal("8");

    @Column(name = "over_capacity_policy", nullable = false)
    private String overCapacityPolicy = "BLOCK";

    @Column(nullable = false)
    private String status = "ENABLED";

    private String remark;

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLineType() {
        return lineType;
    }

    public void setLineType(String lineType) {
        this.lineType = lineType;
    }

    public String getCapacityUnit() {
        return capacityUnit;
    }

    public void setCapacityUnit(String capacityUnit) {
        this.capacityUnit = capacityUnit;
    }

    public BigDecimal getDailyCapacity() {
        return dailyCapacity;
    }

    public void setDailyCapacity(BigDecimal dailyCapacity) {
        this.dailyCapacity = dailyCapacity;
    }

    public BigDecimal getTruckVolume() {
        return truckVolume;
    }

    public void setTruckVolume(BigDecimal truckVolume) {
        this.truckVolume = truckVolume;
    }

    public String getOverCapacityPolicy() {
        return overCapacityPolicy;
    }

    public void setOverCapacityPolicy(String overCapacityPolicy) {
        this.overCapacityPolicy = overCapacityPolicy;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
