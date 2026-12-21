package com.concrete.platform.framework.audit;

import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.framework.security.SecurityUtils;
import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.service.AuditLogService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 操作审计切面：拦截 @Audit 标注的控制器方法，记录操作人、参数（脱敏）、结果与耗时。
 */
@Aspect
@Component
@Order(1)
public class AuditAspect {

    private static final Logger log = LoggerFactory.getLogger(AuditAspect.class);
    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "password", "oldpassword", "newpassword", "confirmpassword", "passwordhash", "token");

    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;

    public AuditAspect(AuditLogService auditLogService, ObjectMapper objectMapper, AppProperties appProperties) {
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
        this.appProperties = appProperties;
    }

    @Around("@annotation(audit)")
    public Object around(ProceedingJoinPoint joinPoint, Audit audit) throws Throwable {
        long start = System.currentTimeMillis();
        boolean success = false;
        String errorMessage = null;
        try {
            Object result = joinPoint.proceed();
            success = true;
            return result;
        } catch (Throwable ex) {
            errorMessage = ex.getMessage();
            throw ex;
        } finally {
            try {
                recordAudit(joinPoint, audit, success, errorMessage, System.currentTimeMillis() - start);
            } catch (Exception ex) {
                log.warn("记录审计日志失败: {}", ex.getMessage());
            }
        }
    }

    private void recordAudit(ProceedingJoinPoint joinPoint, Audit audit, boolean success,
                             String errorMessage, long durationMs) {
        HttpServletRequest request = currentRequest();
        LoginUser current = SecurityUtils.currentUserOptional().orElse(null);
        Long tenantId = current == null ? appProperties.getTenant().getDefaultId() : current.getTenantId();
        auditLogService.record(new AuditLogService.AuditEntry(
                tenantId,
                current == null ? null : current.getId(),
                current == null ? null : current.getUsername(),
                audit.module(),
                audit.action(),
                audit.description(),
                request == null ? null : request.getRequestURI(),
                request == null ? null : request.getMethod(),
                serializeArgs(joinPoint.getArgs()),
                success ? SystemConstants.RESULT_SUCCESS : SystemConstants.RESULT_FAIL,
                errorMessage,
                request == null ? null : clientIp(request),
                durationMs,
                current == null ? null : current.getSiteId()
        ));
    }

    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private String serializeArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        List<Object> serializable = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null || arg instanceof ServletRequest || arg instanceof ServletResponse
                    || arg instanceof BindingResult || arg instanceof LoginUser) {
                continue;
            }
            serializable.add(arg);
        }
        if (serializable.isEmpty()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.valueToTree(serializable);
            maskSensitive(node);
            String json = objectMapper.writeValueAsString(node);
            return json.length() > 4000 ? json.substring(0, 4000) : json;
        } catch (Exception ex) {
            return "[\"<unserializable>\"]";
        }
    }

    private void maskSensitive(JsonNode node) {
        if (node == null) {
            return;
        }
        if (node instanceof ObjectNode objectNode) {
            Iterator<Map.Entry<String, JsonNode>> fields = objectNode.fields();
            List<String> sensitiveKeys = new ArrayList<>();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if (SENSITIVE_FIELDS.contains(field.getKey().toLowerCase())) {
                    sensitiveKeys.add(field.getKey());
                } else {
                    maskSensitive(field.getValue());
                }
            }
            sensitiveKeys.forEach(key -> objectNode.put(key, "******"));
        } else if (node instanceof ArrayNode arrayNode) {
            arrayNode.forEach(this::maskSensitive);
        }
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
