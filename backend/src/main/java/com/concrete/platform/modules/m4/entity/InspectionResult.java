package com.concrete.platform.modules.m4.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "biz_inspection_result")
public class InspectionResult extends BaseEntity {

    @Column(name = "inspection_id", nullable = false)
    private Long inspectionId;
    @Column(name = "item_id")
    private Long itemId;
    @Column(name = "item_name", nullable = false)
    private String itemName;
    @Column(name = "item_code")
    private String itemCode;
    private String unit;
    @Column(name = "result_value", nullable = false)
    private String resultValue;
    @Column(nullable = false)
    private Boolean qualified;
    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    public Long getInspectionId() { return inspectionId; }
    public void setInspectionId(Long inspectionId) { this.inspectionId = inspectionId; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }
    public String getItemCode() { return itemCode; }
    public void setItemCode(String itemCode) { this.itemCode = itemCode; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public String getResultValue() { return resultValue; }
    public void setResultValue(String resultValue) { this.resultValue = resultValue; }
    public Boolean getQualified() { return qualified; }
    public void setQualified(Boolean qualified) { this.qualified = qualified; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
}
