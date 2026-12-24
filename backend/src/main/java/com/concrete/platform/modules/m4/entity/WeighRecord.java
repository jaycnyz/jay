package com.concrete.platform.modules.m4.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "biz_weigh_record")
public class WeighRecord extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;
    @Column(name = "bill_no", nullable = false)
    private String billNo;
    @Column(name = "vehicle_no", nullable = false)
    private String vehicleNo;
    @Column(name = "material_id", nullable = false)
    private Long materialId;
    @Column(name = "supplier_id", nullable = false)
    private Long supplierId;
    @Column(name = "purchase_order_id")
    private Long purchaseOrderId;
    @Column(name = "appointment_id")
    private Long appointmentId;
    @Column(name = "gross_weight", nullable = false)
    private BigDecimal grossWeight;
    @Column(name = "tare_weight", nullable = false)
    private BigDecimal tareWeight;
    @Column(name = "net_weight", nullable = false)
    private BigDecimal netWeight;
    @Column(name = "weighed_at", nullable = false)
    private Instant weighedAt;
    @Column(name = "photo_url")
    private String photoUrl;
    @Column(nullable = false)
    private String source = "MANUAL";
    @Column(nullable = false)
    private String status = "WEIGHED";
    private String remark;

    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public String getBillNo() { return billNo; }
    public void setBillNo(String billNo) { this.billNo = billNo; }
    public String getVehicleNo() { return vehicleNo; }
    public void setVehicleNo(String vehicleNo) { this.vehicleNo = vehicleNo; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public Long getSupplierId() { return supplierId; }
    public void setSupplierId(Long supplierId) { this.supplierId = supplierId; }
    public Long getPurchaseOrderId() { return purchaseOrderId; }
    public void setPurchaseOrderId(Long purchaseOrderId) { this.purchaseOrderId = purchaseOrderId; }
    public Long getAppointmentId() { return appointmentId; }
    public void setAppointmentId(Long appointmentId) { this.appointmentId = appointmentId; }
    public BigDecimal getGrossWeight() { return grossWeight; }
    public void setGrossWeight(BigDecimal grossWeight) { this.grossWeight = grossWeight; }
    public BigDecimal getTareWeight() { return tareWeight; }
    public void setTareWeight(BigDecimal tareWeight) { this.tareWeight = tareWeight; }
    public BigDecimal getNetWeight() { return netWeight; }
    public void setNetWeight(BigDecimal netWeight) { this.netWeight = netWeight; }
    public Instant getWeighedAt() { return weighedAt; }
    public void setWeighedAt(Instant weighedAt) { this.weighedAt = weighedAt; }
    public String getPhotoUrl() { return photoUrl; }
    public void setPhotoUrl(String photoUrl) { this.photoUrl = photoUrl; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
