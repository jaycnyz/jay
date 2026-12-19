package com.concrete.platform.modules.system.service;

import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.framework.security.SecurityUtils;
import com.concrete.platform.modules.system.dto.AuditDtos.AuditLogVo;
import com.concrete.platform.modules.system.entity.SysAuditLog;
import com.concrete.platform.modules.system.repository.SysAuditLogRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class AuditLogService {

    private final SysAuditLogRepository auditLogRepository;
    private final AppProperties appProperties;

    public AuditLogService(SysAuditLogRepository auditLogRepository, AppProperties appProperties) {
        this.auditLogRepository = auditLogRepository;
        this.appProperties = appProperties;
    }

    public record AuditEntry(
            Long tenantId,
            Long userId,
            String username,
            String module,
            String action,
            String description,
            String requestUri,
            String httpMethod,
            String requestParams,
            String result,
            String errorMessage,
            String ip,
            Long durationMs,
            Long siteId
    ) {
    }

    /**
     * 独立事务写入审计日志，避免业务回滚导致审计丢失。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditEntry entry) {
        SysAuditLog log = new SysAuditLog();
        log.setTenantId(entry.tenantId() == null ? 1L : entry.tenantId());
        log.setUserId(entry.userId());
        log.setUsername(truncate(entry.username(), 64));
        log.setSiteId(entry.siteId());
        log.setModule(truncate(entry.module(), 64));
        log.setAction(truncate(entry.action(), 64));
        log.setDescription(truncate(entry.description(), 255));
        log.setRequestUri(truncate(entry.requestUri(), 255));
        log.setHttpMethod(truncate(entry.httpMethod(), 16));
        log.setRequestParams(entry.requestParams());
        log.setResult(entry.result() == null ? "SUCCESS" : entry.result());
        log.setErrorMessage(truncate(entry.errorMessage(), 1000));
        log.setIp(truncate(entry.ip(), 64));
        log.setDurationMs(entry.durationMs());
        auditLogRepository.save(log);
    }

    public PageResult<AuditLogVo> page(int page, int size, String keyword, String module, String result,
                                       Instant startTime, Instant endTime) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = SecurityUtils.currentUser();
        long tenantId = current.getTenantId() == null
                ? appProperties.getTenant().getDefaultId() : current.getTenantId();
        Specification<SysAuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            // 多租户与多站数据隔离：始终按租户过滤，并按当前用户数据范围过滤
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (!current.isAllScope()) {
                if (LoginUser.SCOPE_SITE.equals(current.getDataScope()) && current.getSiteId() != null) {
                    predicates.add(cb.equal(root.get("siteId"), current.getSiteId()));
                } else if (LoginUser.SCOPE_SITE.equals(current.getDataScope())) {
                    predicates.add(cb.disjunction());
                } else {
                    predicates.add(cb.equal(root.get("userId"), current.getId()));
                }
            }
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("username"), "")), pattern),
                        cb.like(cb.lower(root.get("module")), pattern),
                        cb.like(cb.lower(root.get("action")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("requestUri"), "")), pattern)
                ));
            }
            if (StringUtils.hasText(module)) {
                predicates.add(cb.equal(root.get("module"), module.trim()));
            }
            if (StringUtils.hasText(result)) {
                predicates.add(cb.equal(root.get("result"), result.trim()));
            }
            if (startTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startTime));
            }
            if (endTime != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), endTime));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        PageRequest pageRequest = PageRequest.of(normalizedPage - 1, normalizedSize,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<SysAuditLog> pageResult = auditLogRepository.findAll(spec, pageRequest);
        List<AuditLogVo> list = pageResult.getContent().stream().map(this::toVo).toList();
        return PageResult.of(list, pageResult.getTotalElements(), normalizedPage, normalizedSize);
    }

    private AuditLogVo toVo(SysAuditLog log) {
        return new AuditLogVo(log.getId(), log.getUserId(), log.getUsername(), log.getSiteId(), log.getModule(),
                log.getAction(), log.getDescription(), log.getRequestUri(), log.getHttpMethod(),
                log.getRequestParams(), log.getResult(), log.getErrorMessage(), log.getIp(),
                log.getDurationMs(), log.getCreatedAt());
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
