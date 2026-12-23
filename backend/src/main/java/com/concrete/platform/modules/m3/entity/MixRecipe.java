package com.concrete.platform.modules.m3.entity;

import com.concrete.platform.modules.system.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "biz_mix_recipe")
public class MixRecipe extends BaseEntity {

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(name = "strength_grade", nullable = false)
    private String strengthGrade;

    private String slump;

    @Column(name = "impermeability_grade")
    private String impermeabilityGrade;

    @Column(name = "usage_scenario")
    private String usageScenario;

    @Column(nullable = false)
    private String status = "ENABLED";

    private String remark;

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getStrengthGrade() {
        return strengthGrade;
    }

    public void setStrengthGrade(String strengthGrade) {
        this.strengthGrade = strengthGrade;
    }

    public String getSlump() {
        return slump;
    }

    public void setSlump(String slump) {
        this.slump = slump;
    }

    public String getImpermeabilityGrade() {
        return impermeabilityGrade;
    }

    public void setImpermeabilityGrade(String impermeabilityGrade) {
        this.impermeabilityGrade = impermeabilityGrade;
    }

    public String getUsageScenario() {
        return usageScenario;
    }

    public void setUsageScenario(String usageScenario) {
        this.usageScenario = usageScenario;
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
