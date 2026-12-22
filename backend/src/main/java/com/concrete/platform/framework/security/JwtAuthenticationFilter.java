package com.concrete.platform.framework.security;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.modules.system.service.UserAuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String AUTH_COOKIE_NAME = "CP_ACCESS_TOKEN";

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private static final Set<String> PASSWORD_CHANGE_ALLOWED_PATHS = Set.of(
            "/api/auth/login", "/api/auth/logout", "/api/auth/me", "/api/auth/password",
            "/api/auth/csrf", "/api/health");

    private final JwtService jwtService;
    private final TokenBlacklist tokenBlacklist;
    private final UserAuthService userAuthService;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtService jwtService, TokenBlacklist tokenBlacklist,
                                   UserAuthService userAuthService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.tokenBlacklist = tokenBlacklist;
        this.userAuthService = userAuthService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = resolveToken(request);
        if (StringUtils.hasText(token) && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Claims claims = jwtService.parse(token);
                if (!tokenBlacklist.isRevoked(claims.getId())) {
                    Long userId = Long.valueOf(claims.getSubject());
                    LoginUser loginUser = userAuthService.loadById(userId);
                    Object verClaim = claims.get(JwtService.CLAIM_TOKEN_VERSION);
                    boolean versionMatches = verClaim instanceof Number number
                            && loginUser != null
                            && number.longValue() == loginUser.getTokenVersion();
                    if (loginUser != null && loginUser.isEnabled() && versionMatches) {
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                        if (loginUser.isMustChangePassword() && !isAllowedBeforePasswordChange(request)) {
                            writePasswordChangeRequired(response);
                            return;
                        }
                    }
                }
            } catch (Exception ex) {
                log.debug("JWT 校验失败: {}", ex.getMessage());
            }
        }
        filterChain.doFilter(request, response);
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (StringUtils.hasText(header) && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length());
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (AUTH_COOKIE_NAME.equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    private boolean isAllowedBeforePasswordChange(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        return PASSWORD_CHANGE_ALLOWED_PATHS.contains(request.getRequestURI());
    }

    private void writePasswordChangeRequired(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(
                ApiResponse.error(40301, "请先修改初始密码")));
    }
}
