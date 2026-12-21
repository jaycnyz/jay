package com.concrete.platform.modules.m2.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "biz_shift_handover")
public class ShiftHandover extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(name = "line_id", nullable = false)
    private Long lineId;

    @Column(name = "shift_date", nullable = false)
    private LocalDate shiftDate;

    @Column(name = "shift_name", nullable = false)
    private String shiftName;

    @Column(name = "handover_user_id")
    private Long handoverUserId;

    @Column(name = "handover_user_name")
    private String handoverUserName;

    @Column(name = "output_volume", nullable = false)
    private BigDecimal outputVolume = BigDecimal.ZERO;

    @Column(name = "output_trucks", nullable = false)
    private Integer outputTrucks = 0;

    @Column(name = "unfinished_summary")
    private String unfinishedSummary;

    private String remark;

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public Long getLineId() {
        return lineId;
    }

    public void setLineId(Long lineId) {
        this.lineId = lineId;
    }

    public LocalDate getShiftDate() {
        return shiftDate;
    }

    public void setShiftDate(LocalDate shiftDate) {
        this.shiftDate = shiftDate;
    }

    public String getShiftName() {
        return shiftName;
    }

    public void setShiftName(String shiftName) {
        this.shiftName = shiftName;
    }

    public Long getHandoverUserId() {
        return handoverUserId;
    }

    public void setHandoverUserId(Long handoverUserId) {
        this.handoverUserId = handoverUserId;
    }

    public String getHandoverUserName() {
        return handoverUserName;
    }

    public void setHandoverUserName(String handoverUserName) {
        this.handoverUserName = handoverUserName;
    }

    public BigDecimal getOutputVolume() {
        return outputVolume;
    }

    public void setOutputVolume(BigDecimal outputVolume) {
        this.outputVolume = outputVolume;
    }

    public Integer getOutputTrucks() {
        return outputTrucks;
    }

    public void setOutputTrucks(Integer outputTrucks) {
        this.outputTrucks = outputTrucks;
    }

    public String getUnfinishedSummary() {
        return unfinishedSummary;
    }

    public void setUnfinishedSummary(String unfinishedSummary) {
        this.unfinishedSummary = unfinishedSummary;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
