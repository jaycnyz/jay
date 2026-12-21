package com.concrete.platform.modules.m1.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.framework.security.SecurityUtils;
import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.entity.SysOrg;
import com.concrete.platform.modules.system.repository.SysOrgRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * M1 通用数据范围与站点归属解析：沿用 RBAC 的 ALL / SITE / SELF 数据范围。
 */
@Service
public class M1ScopeService {

    private final AppProperties appProperties;
    private final SysOrgRepository orgRepository;

    public M1ScopeService(AppProperties appProperties, SysOrgRepository orgRepository) {
        this.appProperties = appProperties;
        this.orgRepository = orgRepository;
    }

    public LoginUser current() {
        return SecurityUtils.currentUser();
    }

    public long tenantId() {
        return appProperties.getTenant().getDefaultId();
    }

    /**
     * 解析业务数据归属站点：非全局用户只能归属自身站点；全局用户未指定时默认首个站点。
     */
    public Long resolveSiteId(LoginUser current, Long requestedSiteId) {
        long tenantId = tenantId();
        Long resolved = requestedSiteId;
        if (resolved != null) {
            SysOrg org = orgRepository.findByIdAndTenantId(resolved, tenantId)
                    .orElseThrow(() -> BizException.badRequest("所属站点不存在"));
            if (!SystemConstants.ORG_TYPE_SITE.equals(org.getOrgType())) {
                throw BizException.badRequest("所属站点必须是站点类型组织");
            }
        }
        if (!current.isAllScope()) {
            if (current.getSiteId() == null) {
                throw BizException.forbidden("当前账号未绑定站点");
            }
            if (resolved != null && !resolved.equals(current.getSiteId())) {
                throw BizException.forbidden("只能操作本站数据");
            }
            return current.getSiteId();
        }
        if (resolved != null) {
            return resolved;
        }
        List<SysOrg> orgs = orgRepository.findByTenantIdOrderBySortOrderAscIdAsc(tenantId);
        return orgs.stream()
                .filter(o -> SystemConstants.ORG_TYPE_SITE.equals(o.getOrgType()))
                .map(SysOrg::getId)
                .min(Long::compareTo)
                .orElseThrow(() -> BizException.badRequest("请先维护站点组织"));
    }

    /**
     * 校验当前用户是否可以访问指定站点/创建人归属的数据。
     */
    public void assertAccess(LoginUser current, Long siteId, Long createdBy) {
        if (current.isAllScope()) {
            return;
        }
        if (LoginUser.SCOPE_SITE.equals(current.getDataScope())) {
            if (current.getSiteId() != null && current.getSiteId().equals(siteId)) {
                return;
            }
            throw BizException.forbidden("无权访问其他站点数据");
        }
        if (current.getId().equals(createdBy)) {
            return;
        }
        throw BizException.forbidden("无权访问他人数据");
    }
}
