package com.concrete.platform.modules.m3.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "biz_mix_recipe_item")
public class MixRecipeItem extends BaseEntity {

    @Column(name = "version_id", nullable = false)
    private Long versionId;

    @Column(name = "material_name", nullable = false)
    private String materialName;

    @Column(name = "material_code")
    private String materialCode;

    @Column(name = "material_type", nullable = false)
    private String materialType = "OTHER";

    @Column(name = "theoretical_dosage", nullable = false)
    private BigDecimal theoreticalDosage;

    @Column(name = "moisture_content", nullable = false)
    private BigDecimal moistureContent = BigDecimal.ZERO;

    @Column(name = "loss_rate", nullable = false)
    private BigDecimal lossRate = BigDecimal.ZERO;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    private String remark;

    public Long getVersionId() {
        return versionId;
    }

    public void setVersionId(Long versionId) {
        this.versionId = versionId;
    }

    public String getMaterialName() {
        return materialName;
    }

    public void setMaterialName(String materialName) {
        this.materialName = materialName;
    }

    public String getMaterialCode() {
        return materialCode;
    }

    public void setMaterialCode(String materialCode) {
        this.materialCode = materialCode;
    }

    public String getMaterialType() {
        return materialType;
    }

    public void setMaterialType(String materialType) {
        this.materialType = materialType;
    }

    public BigDecimal getTheoreticalDosage() {
        return theoreticalDosage;
    }

    public void setTheoreticalDosage(BigDecimal theoreticalDosage) {
        this.theoreticalDosage = theoreticalDosage;
    }

    public BigDecimal getMoistureContent() {
        return moistureContent;
    }

    public void setMoistureContent(BigDecimal moistureContent) {
        this.moistureContent = moistureContent;
    }

    public BigDecimal getLossRate() {
        return lossRate;
    }

    public void setLossRate(BigDecimal lossRate) {
        this.lossRate = lossRate;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
