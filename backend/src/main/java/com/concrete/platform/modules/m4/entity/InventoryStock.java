package com.concrete.platform.modules.m4.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "biz_inventory_stock")
public class InventoryStock extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;
    @Column(name = "material_id", nullable = false)
    private Long materialId;
    @Column(name = "batch_id", nullable = false)
    private Long batchId;
    @Column(name = "batch_no", nullable = false)
    private String batchNo;
    @Column(nullable = false)
    private BigDecimal quantity = BigDecimal.ZERO;

    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public Long getBatchId() { return batchId; }
    public void setBatchId(Long batchId) { this.batchId = batchId; }
    public String getBatchNo() { return batchNo; }
    public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
}
