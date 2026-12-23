package com.concrete.platform.modules.m3.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "biz_trial_mix")
public class TrialMix extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(name = "trial_no", nullable = false)
    private String trialNo;

    @Column(name = "recipe_id", nullable = false)
    private Long recipeId;

    @Column(name = "version_id", nullable = false)
    private Long versionId;

    @Column(name = "trial_date", nullable = false)
    private LocalDate trialDate;

    @Column(name = "material_batches")
    private String materialBatches;

    private String slump;

    @Column(name = "strength_7d")
    private BigDecimal strength7d;

    @Column(name = "strength_28d")
    private BigDecimal strength28d;

    @Column(nullable = false)
    private String conclusion = "PENDING";

    private String remark;

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public String getTrialNo() {
        return trialNo;
    }

    public void setTrialNo(String trialNo) {
        this.trialNo = trialNo;
    }

    public Long getRecipeId() {
        return recipeId;
    }

    public void setRecipeId(Long recipeId) {
        this.recipeId = recipeId;
    }

    public Long getVersionId() {
        return versionId;
    }

    public void setVersionId(Long versionId) {
        this.versionId = versionId;
    }

    public LocalDate getTrialDate() {
        return trialDate;
    }

    public void setTrialDate(LocalDate trialDate) {
        this.trialDate = trialDate;
    }

    public String getMaterialBatches() {
        return materialBatches;
    }

    public void setMaterialBatches(String materialBatches) {
        this.materialBatches = materialBatches;
    }

    public String getSlump() {
        return slump;
    }

    public void setSlump(String slump) {
        this.slump = slump;
    }

    public BigDecimal getStrength7d() {
        return strength7d;
    }

    public void setStrength7d(BigDecimal strength7d) {
        this.strength7d = strength7d;
    }

    public BigDecimal getStrength28d() {
        return strength28d;
    }

    public void setStrength28d(BigDecimal strength28d) {
        this.strength28d = strength28d;
    }

    public String getConclusion() {
        return conclusion;
    }

    public void setConclusion(String conclusion) {
        this.conclusion = conclusion;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
