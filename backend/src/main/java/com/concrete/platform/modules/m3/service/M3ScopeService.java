package com.concrete.platform.modules.m3.service;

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
 * M3 通用站点范围解析与校验：沿用 RBAC 用户身份，M3 配方/版本/试配/单价均按站点隔离。
 */
@Service
public class M3ScopeService {

    private final AppProperties appProperties;
    private final SysOrgRepository orgRepository;

    public M3ScopeService(AppProperties appProperties, SysOrgRepository orgRepository) {
        this.appProperties = appProperties;
        this.orgRepository = orgRepository;
    }

    public LoginUser current() {
        return SecurityUtils.currentUser();
    }

    public long tenantId() {
        return appProperties.getTenant().getDefaultId();
    }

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

    public void assertSiteAccess(LoginUser current, Long siteId) {
        if (current.isAllScope()) {
            return;
        }
        if (current.getSiteId() != null && current.getSiteId().equals(siteId)) {
            return;
        }
        throw BizException.forbidden("无权访问其他站点数据");
    }

    public boolean canAccess(LoginUser current, Long siteId) {
        if (current.isAllScope()) {
            return true;
        }
        return current.getSiteId() != null && current.getSiteId().equals(siteId);
    }
}
