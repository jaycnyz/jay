package com.concrete.platform.modules.m4.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "biz_material_batch")
public class MaterialBatch extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;
    @Column(name = "batch_no", nullable = false)
    private String batchNo;
    @Column(name = "material_id", nullable = false)
    private Long materialId;
    @Column(name = "supplier_id", nullable = false)
    private Long supplierId;
    @Column(name = "weigh_record_id", nullable = false)
    private Long weighRecordId;
    @Column(name = "purchase_order_id")
    private Long purchaseOrderId;
    @Column(name = "net_weight", nullable = false)
    private BigDecimal netWeight;
    @Column(name = "moisture_content", nullable = false)
    private BigDecimal moistureContent = BigDecimal.ZERO;
    @Column(name = "inspection_conclusion", nullable = false)
    private String inspectionConclusion;
    @Column(name = "inspection_id")
    private Long inspectionId;
    @Column(nullable = false)
    private String status;
    @Column(name = "inbound_time")
    private Instant inboundTime;
    private String remark;

    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public String getBatchNo() { return batchNo; }
    public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public Long getSupplierId() { return supplierId; }
    public void setSupplierId(Long supplierId) { this.supplierId = supplierId; }
    public Long getWeighRecordId() { return weighRecordId; }
    public void setWeighRecordId(Long weighRecordId) { this.weighRecordId = weighRecordId; }
    public Long getPurchaseOrderId() { return purchaseOrderId; }
    public void setPurchaseOrderId(Long purchaseOrderId) { this.purchaseOrderId = purchaseOrderId; }
    public BigDecimal getNetWeight() { return netWeight; }
    public void setNetWeight(BigDecimal netWeight) { this.netWeight = netWeight; }
    public BigDecimal getMoistureContent() { return moistureContent; }
    public void setMoistureContent(BigDecimal moistureContent) { this.moistureContent = moistureContent; }
    public String getInspectionConclusion() { return inspectionConclusion; }
    public void setInspectionConclusion(String inspectionConclusion) { this.inspectionConclusion = inspectionConclusion; }
    public Long getInspectionId() { return inspectionId; }
    public void setInspectionId(Long inspectionId) { this.inspectionId = inspectionId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getInboundTime() { return inboundTime; }
    public void setInboundTime(Instant inboundTime) { this.inboundTime = inboundTime; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
