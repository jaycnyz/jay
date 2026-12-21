package com.concrete.platform.modules.m1.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "biz_order")
public class BizOrder extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(name = "order_no", nullable = false)
    private String orderNo;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "construction_site_id", nullable = false)
    private Long constructionSiteId;

    @Column(name = "contract_id")
    private Long contractId;

    @Column(name = "strength_grade", nullable = false)
    private String strengthGrade;

    @Column(nullable = false)
    private BigDecimal volume;

    @Column(name = "pouring_time", nullable = false)
    private Instant pouringTime;

    private String slump;

    @Column(name = "pump_method")
    private String pumpMethod;

    @Column(name = "special_requirements")
    private String specialRequirements;

    @Column(nullable = false)
    private String status = "DRAFT";

    private String remark;

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public Long getConstructionSiteId() {
        return constructionSiteId;
    }

    public void setConstructionSiteId(Long constructionSiteId) {
        this.constructionSiteId = constructionSiteId;
    }

    public Long getContractId() {
        return contractId;
    }

    public void setContractId(Long contractId) {
        this.contractId = contractId;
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

    public Instant getPouringTime() {
        return pouringTime;
    }

    public void setPouringTime(Instant pouringTime) {
        this.pouringTime = pouringTime;
    }

    public String getSlump() {
        return slump;
    }

    public void setSlump(String slump) {
        this.slump = slump;
    }

    public String getPumpMethod() {
        return pumpMethod;
    }

    public void setPumpMethod(String pumpMethod) {
        this.pumpMethod = pumpMethod;
    }

    public String getSpecialRequirements() {
        return specialRequirements;
    }

    public void setSpecialRequirements(String specialRequirements) {
        this.specialRequirements = specialRequirements;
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
