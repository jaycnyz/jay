package com.concrete.platform.modules.m4.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "biz_inspection_record")
public class InspectionRecord extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;
    @Column(name = "batch_id", nullable = false)
    private Long batchId;
    @Column(name = "batch_no", nullable = false)
    private String batchNo;
    @Column(name = "weigh_record_id", nullable = false)
    private Long weighRecordId;
    @Column(name = "material_id", nullable = false)
    private Long materialId;
    @Column(name = "supplier_id", nullable = false)
    private Long supplierId;
    @Column(name = "inspected_at", nullable = false)
    private Instant inspectedAt;
    @Column(nullable = false)
    private String conclusion;
    @Column(name = "moisture_content", nullable = false)
    private BigDecimal moistureContent = BigDecimal.ZERO;
    private String remark;

    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public Long getBatchId() { return batchId; }
    public void setBatchId(Long batchId) { this.batchId = batchId; }
    public String getBatchNo() { return batchNo; }
    public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
    public Long getWeighRecordId() { return weighRecordId; }
    public void setWeighRecordId(Long weighRecordId) { this.weighRecordId = weighRecordId; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public Long getSupplierId() { return supplierId; }
    public void setSupplierId(Long supplierId) { this.supplierId = supplierId; }
    public Instant getInspectedAt() { return inspectedAt; }
    public void setInspectedAt(Instant inspectedAt) { this.inspectedAt = inspectedAt; }
    public String getConclusion() { return conclusion; }
    public void setConclusion(String conclusion) { this.conclusion = conclusion; }
    public BigDecimal getMoistureContent() { return moistureContent; }
    public void setMoistureContent(BigDecimal moistureContent) { this.moistureContent = moistureContent; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
