package com.concrete.platform.modules.m4.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "biz_stocktake")
public class Stocktake extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;
    @Column(name = "stocktake_no", nullable = false)
    private String stocktakeNo;
    @Column(name = "batch_id", nullable = false)
    private Long batchId;
    @Column(name = "material_id", nullable = false)
    private Long materialId;
    @Column(name = "batch_no", nullable = false)
    private String batchNo;
    @Column(name = "book_quantity", nullable = false)
    private BigDecimal bookQuantity;
    @Column(name = "counted_quantity", nullable = false)
    private BigDecimal countedQuantity;
    @Column(name = "diff_quantity", nullable = false)
    private BigDecimal diffQuantity;
    @Column(nullable = false)
    private String result;
    @Column(name = "stocktake_date", nullable = false)
    private LocalDate stocktakeDate;
    private String remark;

    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public String getStocktakeNo() { return stocktakeNo; }
    public void setStocktakeNo(String stocktakeNo) { this.stocktakeNo = stocktakeNo; }
    public Long getBatchId() { return batchId; }
    public void setBatchId(Long batchId) { this.batchId = batchId; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public String getBatchNo() { return batchNo; }
    public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
    public BigDecimal getBookQuantity() { return bookQuantity; }
    public void setBookQuantity(BigDecimal bookQuantity) { this.bookQuantity = bookQuantity; }
    public BigDecimal getCountedQuantity() { return countedQuantity; }
    public void setCountedQuantity(BigDecimal countedQuantity) { this.countedQuantity = countedQuantity; }
    public BigDecimal getDiffQuantity() { return diffQuantity; }
    public void setDiffQuantity(BigDecimal diffQuantity) { this.diffQuantity = diffQuantity; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public LocalDate getStocktakeDate() { return stocktakeDate; }
    public void setStocktakeDate(LocalDate stocktakeDate) { this.stocktakeDate = stocktakeDate; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
