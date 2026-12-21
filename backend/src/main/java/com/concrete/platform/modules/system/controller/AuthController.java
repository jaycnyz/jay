package com.concrete.platform.modules.system.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.JwtAuthenticationFilter;
import com.concrete.platform.modules.system.dto.AuthDtos.ChangePasswordRequest;
import com.concrete.platform.modules.system.dto.AuthDtos.LoginRequest;
import com.concrete.platform.modules.system.dto.AuthDtos.LoginResponse;
import com.concrete.platform.modules.system.dto.AuthDtos.MeResponse;
import com.concrete.platform.modules.system.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AppProperties appProperties;
    private final CookieCsrfTokenRepository csrfTokenRepository;

    public AuthController(AuthService authService,
                          AppProperties appProperties,
                          CookieCsrfTokenRepository csrfTokenRepository) {
        this.authService = authService;
        this.appProperties = appProperties;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    @GetMapping("/csrf")
    public ApiResponse<Map<String, String>> csrf(HttpServletRequest request, HttpServletResponse response) {
        CsrfToken token = csrfTokenRepository.loadToken(request);
        if (token == null) {
            token = csrfTokenRepository.generateToken(request);
            csrfTokenRepository.saveToken(token, request, response);
        }
        return ApiResponse.ok(Map.of("token", token.getToken(), "headerName", token.getHeaderName()));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                            HttpServletRequest httpRequest,
                                            HttpServletResponse httpResponse) {
        LoginResponse response = authService.login(request, httpRequest);
        writeAuthCookie(httpResponse, response.token(), response.expiresIn());
        return ApiResponse.ok(response);
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @CookieValue(value = JwtAuthenticationFilter.AUTH_COOKIE_NAME, required = false) String cookieToken,
            HttpServletResponse httpResponse) {
        String token = null;
        if (authorization != null && authorization.startsWith("Bearer ")) {
            token = authorization.substring(7);
        } else if (cookieToken != null) {
            token = cookieToken;
        }
        authService.logout(token);
        clearAuthCookie(httpResponse);
        return ApiResponse.ok();
    }

    @GetMapping("/me")
    public ApiResponse<MeResponse> me() {
        return ApiResponse.ok(authService.me());
    }

    @PutMapping("/password")
    @Audit(module = "认证", action = "修改密码")
    public ApiResponse<LoginResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                                     HttpServletResponse httpResponse) {
        LoginResponse response = authService.changePassword(request);
        writeAuthCookie(httpResponse, response.token(), response.expiresIn());
        return ApiResponse.ok(response);
    }

    private void writeAuthCookie(HttpServletResponse response, String token, long maxAgeSeconds) {
        ResponseCookie cookie = ResponseCookie.from(JwtAuthenticationFilter.AUTH_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(appProperties.getCookie().isSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAgeSeconds)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearAuthCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(JwtAuthenticationFilter.AUTH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(appProperties.getCookie().isSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
