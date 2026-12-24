package com.concrete.platform.modules.m2.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "biz_production_task")
public class ProductionTask extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(name = "task_no", nullable = false)
    private String taskNo;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "construction_site_id", nullable = false)
    private Long constructionSiteId;

    @Column(name = "line_id", nullable = false)
    private Long lineId;

    @Column(name = "plan_date", nullable = false)
    private LocalDate planDate;

    @Column(name = "planned_start", nullable = false)
    private Instant plannedStart;

    @Column(name = "planned_end", nullable = false)
    private Instant plannedEnd;

    @Column(nullable = false)
    private Integer priority = 5;

    @Column(name = "is_inserted", nullable = false)
    private Boolean isInserted = Boolean.FALSE;

    @Column(name = "strength_grade", nullable = false)
    private String strengthGrade;

    @Column(nullable = false)
    private BigDecimal volume;

    @Column(name = "truck_volume", nullable = false)
    private BigDecimal truckVolume = new BigDecimal("8");

    @Column(name = "truck_count", nullable = false)
    private Integer truckCount = 1;

    @Column(name = "recipe_version_placeholder")
    private String recipeVersionPlaceholder;

    @Column(name = "recipe_version_id")
    private Long recipeVersionId;

    @Column(nullable = false)
    private String status = "DRAFT";

    private String remark;

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public String getTaskNo() {
        return taskNo;
    }

    public void setTaskNo(String taskNo) {
        this.taskNo = taskNo;
    }

    public Long getOrderId() {
        return orderId;
    }

    public void setOrderId(Long orderId) {
        this.orderId = orderId;
    }

    public Long getConstructionSiteId() {
        return constructionSiteId;
    }

    public void setConstructionSiteId(Long constructionSiteId) {
        this.constructionSiteId = constructionSiteId;
    }

    public Long getLineId() {
        return lineId;
    }

    public void setLineId(Long lineId) {
        this.lineId = lineId;
    }

    public LocalDate getPlanDate() {
        return planDate;
    }

    public void setPlanDate(LocalDate planDate) {
        this.planDate = planDate;
    }

    public Instant getPlannedStart() {
        return plannedStart;
    }

    public void setPlannedStart(Instant plannedStart) {
        this.plannedStart = plannedStart;
    }

    public Instant getPlannedEnd() {
        return plannedEnd;
    }

    public void setPlannedEnd(Instant plannedEnd) {
        this.plannedEnd = plannedEnd;
    }

    public Integer getPriority() {
        return priority;
    }

    public void setPriority(Integer priority) {
        this.priority = priority;
    }

    public Boolean getIsInserted() {
        return isInserted;
    }

    public void setIsInserted(Boolean isInserted) {
        this.isInserted = isInserted;
    }

    public String getStrengthGrade() {
        return strengthGrade;
    }

    public void setStrengthGrade(String strengthGrade) {
        this.strengthGrade = strengthGrade;
    }

    public BigDecimal getVolume() {
        return volume;
    }

    public void setVolume(BigDecimal volume) {
        this.volume = volume;
    }

    public BigDecimal getTruckVolume() {
        return truckVolume;
    }

    public void setTruckVolume(BigDecimal truckVolume) {
        this.truckVolume = truckVolume;
    }

    public Integer getTruckCount() {
        return truckCount;
    }

    public void setTruckCount(Integer truckCount) {
        this.truckCount = truckCount;
    }

    public String getRecipeVersionPlaceholder() {
        return recipeVersionPlaceholder;
    }

    public void setRecipeVersionPlaceholder(String recipeVersionPlaceholder) {
        this.recipeVersionPlaceholder = recipeVersionPlaceholder;
    }

    public Long getRecipeVersionId() {
        return recipeVersionId;
    }

    public void setRecipeVersionId(Long recipeVersionId) {
        this.recipeVersionId = recipeVersionId;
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
