package com.concrete.platform.modules.m4.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "biz_material_issue")
public class MaterialIssue extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;
    @Column(name = "issue_no", nullable = false)
    private String issueNo;
    @Column(name = "issue_type", nullable = false)
    private String issueType;
    @Column(name = "task_id")
    private Long taskId;
    @Column(name = "recipe_version_id")
    private Long recipeVersionId;
    @Column(name = "material_id", nullable = false)
    private Long materialId;
    @Column(name = "batch_id")
    private Long batchId;
    @Column(nullable = false)
    private BigDecimal quantity;
    @Column(name = "theoretical_quantity")
    private BigDecimal theoreticalQuantity;
    @Column(name = "diff_quantity")
    private BigDecimal diffQuantity;
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt = Instant.now();
    private String remark;

    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public String getIssueNo() { return issueNo; }
    public void setIssueNo(String issueNo) { this.issueNo = issueNo; }
    public String getIssueType() { return issueType; }
    public void setIssueType(String issueType) { this.issueType = issueType; }
    public Long getTaskId() { return taskId; }
    public void setTaskId(Long taskId) { this.taskId = taskId; }
    public Long getRecipeVersionId() { return recipeVersionId; }
    public void setRecipeVersionId(Long recipeVersionId) { this.recipeVersionId = recipeVersionId; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public Long getBatchId() { return batchId; }
    public void setBatchId(Long batchId) { this.batchId = batchId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getTheoreticalQuantity() { return theoreticalQuantity; }
    public void setTheoreticalQuantity(BigDecimal theoreticalQuantity) { this.theoreticalQuantity = theoreticalQuantity; }
    public BigDecimal getDiffQuantity() { return diffQuantity; }
    public void setDiffQuantity(BigDecimal diffQuantity) { this.diffQuantity = diffQuantity; }
    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant occurredAt) { this.occurredAt = occurredAt; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
