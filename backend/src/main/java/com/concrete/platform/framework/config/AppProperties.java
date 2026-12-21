package com.concrete.platform.framework.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Jwt jwt = new Jwt();
    private final Admin admin = new Admin();
    private final Security security = new Security();
    private final Cookie cookie = new Cookie();
    private final Cors cors = new Cors();
    private final Tenant tenant = new Tenant();

    public Jwt getJwt() {
        return jwt;
    }

    public Admin getAdmin() {
        return admin;
    }

    public Security getSecurity() {
        return security;
    }

    public Cookie getCookie() {
        return cookie;
    }

    public Cors getCors() {
        return cors;
    }

    public Tenant getTenant() {
        return tenant;
    }

    public static class Jwt {
        private String secret;
        private long expirationMinutes = 120;
        private String issuer = "concrete-platform";

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public long getExpirationMinutes() {
            return expirationMinutes;
        }

        public void setExpirationMinutes(long expirationMinutes) {
            this.expirationMinutes = expirationMinutes;
        }

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }
    }

    public static class Admin {
        private String initialPassword = "";
        private boolean forcePasswordChange = true;

        public String getInitialPassword() {
            return initialPassword;
        }

        public void setInitialPassword(String initialPassword) {
            this.initialPassword = initialPassword;
        }

        public boolean isForcePasswordChange() {
            return forcePasswordChange;
        }

        public void setForcePasswordChange(boolean forcePasswordChange) {
            this.forcePasswordChange = forcePasswordChange;
        }
    }

    public static class Security {
        private int maxLoginFailures = 5;
        private int lockMinutes = 15;
        /** 是否信任反向代理传入的 X-Forwarded-For 作为客户端 IP（仅在后端不直接对外暴露时开启） */
        private boolean trustProxy = false;

        public int getMaxLoginFailures() {
            return maxLoginFailures;
        }

        public void setMaxLoginFailures(int maxLoginFailures) {
            this.maxLoginFailures = maxLoginFailures;
        }

        public int getLockMinutes() {
            return lockMinutes;
        }

        public void setLockMinutes(int lockMinutes) {
            this.lockMinutes = lockMinutes;
        }

        public boolean isTrustProxy() {
            return trustProxy;
        }

        public void setTrustProxy(boolean trustProxy) {
            this.trustProxy = trustProxy;
        }
    }

    public static class Cookie {
        private boolean secure = true;

        public boolean isSecure() {
            return secure;
        }

        public void setSecure(boolean secure) {
            this.secure = secure;
        }
    }

    public static class Cors {
        private String allowedOrigins = "http://localhost:5173";

        public String getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(String allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }

        public List<String> allowedOriginList() {
            return Arrays.stream(allowedOrigins.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
        }
    }

    public static class Tenant {
        private long defaultId = 1L;

        public long getDefaultId() {
            return defaultId;
        }

        public void setDefaultId(long defaultId) {
            this.defaultId = defaultId;
        }
    }
}
