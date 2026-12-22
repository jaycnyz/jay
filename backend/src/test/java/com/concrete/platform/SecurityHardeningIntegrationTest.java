package com.concrete.platform;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityHardeningIntegrationTest extends AbstractIntegrationTest {

    private static final long SITE_ONE_ID = 2L;

    @Test
    void nonAdminCannotAssignAdminRoleOrRolesBeyondOwnPermissions() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String password = "Site@123456";

        long userManagerRoleId = createRole(adminToken, "USER_MGR_" + suffix, "SITE", List.of(10, 11, 12));
        long highRoleId = createRole(adminToken, "HIGH_" + suffix, "SITE", List.of(20, 21, 22));
        long siteUserId = createUser(adminToken, "mgr_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID,
                List.of(userManagerRoleId));

        String siteToken = login("mgr_" + suffix, password);

        // 角色下拉不包含 ADMIN
        MvcResult optionsResult = mockMvc.perform(get("/api/system/roles/options")
                        .header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andReturn();
        String optionsBody = readBody(optionsResult).toString();
        assertThat(optionsBody).doesNotContain("\"code\":\"ADMIN\"");

        // 给自己分配 ADMIN 角色被拒绝
        mockMvc.perform(put("/api/system/users/" + siteUserId)
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "realName", "站点用户",
                                "orgId", SITE_ONE_ID,
                                "siteId", SITE_ONE_ID,
                                "roleIds", List.of(1)
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        // 创建用户时分配 ADMIN 角色被拒绝
        mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", "evil_" + suffix,
                                "password", password,
                                "realName", "越权用户",
                                "orgId", SITE_ONE_ID,
                                "siteId", SITE_ONE_ID,
                                "roleIds", List.of(1)
                        ))))
                .andExpect(status().isForbidden());

        // 分配权限超出自身的角色被拒绝
        mockMvc.perform(put("/api/system/users/" + siteUserId)
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "realName", "站点用户",
                                "orgId", SITE_ONE_ID,
                                "siteId", SITE_ONE_ID,
                                "roleIds", List.of(highRoleId)
                        ))))
                .andExpect(status().isForbidden());
    }

    @Test
    void nonAdminCannotEscalateViaRoleManagement() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String password = "Role@123456";

        long roleAdminId = createRole(adminToken, "ROLE_MGR_" + suffix, "SITE", List.of(20, 21, 22));
        long peerRoleId = createRole(adminToken, "PEER_" + suffix, "SITE", List.of(20));
        long siteUserId = createUser(adminToken, "rolemgr_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID,
                List.of(roleAdminId));
        String siteToken = login("rolemgr_" + suffix, password);

        // 不能修改自己持有的角色（防止自提权）
        mockMvc.perform(put("/api/system/roles/" + roleAdminId)
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "ROLE_MGR_" + suffix,
                                "name", "自提权",
                                "dataScope", "ALL",
                                "status", "ENABLED",
                                "permissionIds", List.of(20, 21, 22)
                        ))))
                .andExpect(status().isForbidden());

        // 不能修改内置管理员角色
        mockMvc.perform(put("/api/system/roles/1")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "ADMIN",
                                "name", "平台管理员",
                                "dataScope", "ALL",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isForbidden());

        // 不能给其他角色授予自己不具备的权限
        mockMvc.perform(put("/api/system/roles/" + peerRoleId)
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "PEER_" + suffix,
                                "name", "越权授权",
                                "dataScope", "SITE",
                                "status", "ENABLED",
                                "permissionIds", List.of(20, 30)
                        ))))
                .andExpect(status().isForbidden());

        // 不能把其他角色的数据范围提升到 ALL
        mockMvc.perform(put("/api/system/roles/" + peerRoleId)
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "PEER_" + suffix,
                                "name", "越权范围",
                                "dataScope", "ALL",
                                "status", "ENABLED",
                                "permissionIds", List.of(20)
                        ))))
                .andExpect(status().isForbidden());

        // 创建超出自身范围的 ALL 角色被拒绝
        mockMvc.perform(post("/api/system/roles")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "ESC_ALL_" + suffix,
                                "name", "越权角色",
                                "dataScope", "ALL",
                                "status", "ENABLED",
                                "permissionIds", List.of(20)
                        ))))
                .andExpect(status().isForbidden());
    }

    @Test
    void editingBuiltInAdminRoleKeepsPermissionMappings() throws Exception {
        String adminToken = loginAsAdmin();
        int beforeCount = adminRolePermissionCount(adminToken);
        assertThat(beforeCount).isGreaterThan(0);

        mockMvc.perform(put("/api/system/roles/1")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "ADMIN",
                                "name", "平台管理员",
                                "description", "内置管理员",
                                "dataScope", "ALL",
                                "status", "ENABLED",
                                "permissionIds", List.of()
                        ))))
                .andExpect(status().isOk());

        assertThat(adminRolePermissionCount(adminToken)).isEqualTo(beforeCount);
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissions").isNotEmpty());
    }

    @Test
    void buttonPermissionWithoutParentMenuIsRejected() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        mockMvc.perform(post("/api/system/roles")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "ORPHAN_" + suffix,
                                "name", "孤立按钮权限",
                                "dataScope", "SITE",
                                "status", "ENABLED",
                                "permissionIds", List.of(11)
                        ))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void resetPasswordInvalidatesOldTokenAndForcesPasswordChange() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String username = "pwd_" + suffix;
        String initialPassword = "Init@123456";
        String resetPassword = "Reset@123456";
        String newPassword = "Newer@123456";
        long userId = createUser(adminToken, username, initialPassword, SITE_ONE_ID, SITE_ONE_ID, List.of());

        String oldToken = login(username, initialPassword);
        mockMvc.perform(put("/api/system/users/" + userId + "/password/reset")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", resetPassword))))
                .andExpect(status().isOk());

        // 重置密码后旧令牌立即失效
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(oldToken)))
                .andExpect(status().isUnauthorized());

        String resetToken = login(username, resetPassword);
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(resetToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(true));
        // 强制改密期间仍允许获取 CSRF 令牌，否则前端无法完成改密提交
        mockMvc.perform(get("/api/auth/csrf").header("Authorization", bearer(resetToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());
        // 强制改密前禁止访问业务接口
        mockMvc.perform(get("/api/system/orgs/tree").header("Authorization", bearer(resetToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));

        MvcResult changeResult = mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", bearer(resetToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("oldPassword", resetPassword, "newPassword", newPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(false))
                .andReturn();
        String newToken = readBody(changeResult).path("data").path("token").asText();

        // 改密后旧令牌失效，新令牌可正常访问
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(resetToken)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/system/orgs/tree").header("Authorization", bearer(newToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(newToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(false));
    }

    @Test
    void loginLockedAfterRepeatedFailures() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String username = "lock_" + suffix;
        String password = "Lock@123456";
        createUser(adminToken, username, password, SITE_ONE_ID, SITE_ONE_ID, List.of());

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(withCsrf(post("/api/auth/login"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", username, "password", "Wrong@123456"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(42900));
    }

    @Test
    void auditLogIsIsolatedBySite() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String password = "Audit@123456";

        MvcResult siteResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "SITE-AUDIT-" + suffix,
                                "name", "审计测试站点",
                                "orgType", "SITE",
                                "sortOrder", 5,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long siteTwoId = readBody(siteResult).path("data").path("id").asLong();

        String siteTwoUsername = "audit_site2_" + suffix;
        createUser(adminToken, siteTwoUsername, password, siteTwoId, siteTwoId, List.of());
        login(siteTwoUsername, password);

        long auditRoleId = createRole(adminToken, "AUDIT_SITE_" + suffix, "SITE", List.of(50));
        String siteOneUsername = "audit_site1_" + suffix;
        createUser(adminToken, siteOneUsername, password, SITE_ONE_ID, SITE_ONE_ID, List.of(auditRoleId));
        String siteOneToken = login(siteOneUsername, password);

        MvcResult listResult = mockMvc.perform(get("/api/system/audit-logs")
                        .param("size", "100")
                        .header("Authorization", bearer(siteOneToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode list = readBody(listResult).path("data").path("list");
        assertThat(list.size()).isGreaterThan(0);
        for (JsonNode item : list) {
            assertThat(item.path("siteId").asLong()).isEqualTo(SITE_ONE_ID);
            assertThat(item.path("username").asText()).isNotEqualTo(siteTwoUsername);
        }
        assertThat(list.toString()).doesNotContain(siteTwoUsername);
    }

    @Test
    void loginLockoutUsesTrustedProxyClientIpAndIgnoresSpoofedHeaders() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String password = "Proxy@123456";
        String usernameA = "proxy_a_" + suffix;
        String usernameB = "proxy_b_" + suffix;
        String usernameC = "proxy_c_" + suffix;
        createUser(adminToken, usernameA, password, SITE_ONE_ID, SITE_ONE_ID, List.of());
        createUser(adminToken, usernameB, password, SITE_ONE_ID, SITE_ONE_ID, List.of());
        createUser(adminToken, usernameC, password, SITE_ONE_ID, SITE_ONE_ID, List.of());

        // 可信代理（127.0.0.1）下按 X-Real-IP 区分客户端：客户端 10.0.0.11 连续失败被锁定
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(withCsrf(post("/api/auth/login"))
                            .with(request -> {
                                request.setRemoteAddr("127.0.0.1");
                                return request;
                            })
                            .header("X-Real-IP", "10.0.0.11")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", usernameA, "password", "Wrong@123456"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .with(request -> {
                            request.setRemoteAddr("127.0.0.1");
                            return request;
                        })
                        .header("X-Real-IP", "10.0.0.11")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", usernameA, "password", password))))
                .andExpect(status().isTooManyRequests());
        // 同一代理后其他客户端不受影响（避免 Nginx 代理 IP 失真导致误锁）
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .with(request -> {
                            request.setRemoteAddr("127.0.0.1");
                            return request;
                        })
                        .header("X-Real-IP", "10.0.0.12")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", usernameA, "password", password))))
                .andExpect(status().isOk());

        // 无 X-Real-IP 时取 X-Forwarded-For 最右侧地址（代理追加的真实客户端），不采信左侧伪造值
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(withCsrf(post("/api/auth/login"))
                            .with(request -> {
                                request.setRemoteAddr("127.0.0.1");
                                return request;
                            })
                            .header("X-Forwarded-For", "1.2.3.4, 10.0.0.21")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", usernameB, "password", "Wrong@123456"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .with(request -> {
                            request.setRemoteAddr("127.0.0.1");
                            return request;
                        })
                        .header("X-Forwarded-For", "10.0.0.21")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", usernameB, "password", password))))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .with(request -> {
                            request.setRemoteAddr("127.0.0.1");
                            return request;
                        })
                        .header("X-Forwarded-For", "10.0.0.22")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", usernameB, "password", password))))
                .andExpect(status().isOk());

        // 非可信代理来源伪造 X-Real-IP / X-Forwarded-For 无效：按 TCP 对端地址 203.0.113.5 计数
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(withCsrf(post("/api/auth/login"))
                            .with(request -> {
                                request.setRemoteAddr("203.0.113.5");
                                return request;
                            })
                            .header("X-Real-IP", "10.0.0.99")
                            .header("X-Forwarded-For", "10.0.0.99")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", usernameC, "password", "Wrong@123456"))))
                    .andExpect(status().isUnauthorized());
        }
        // 更换伪造头不能绕过锁定
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .with(request -> {
                            request.setRemoteAddr("203.0.113.5");
                            return request;
                        })
                        .header("X-Real-IP", "10.0.0.100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", usernameC, "password", password))))
                .andExpect(status().isTooManyRequests());
        // 被伪造的 10.0.0.99 并未被锁定
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .with(request -> {
                            request.setRemoteAddr("127.0.0.1");
                            return request;
                        })
                        .header("X-Real-IP", "10.0.0.99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", usernameC, "password", password))))
                .andExpect(status().isOk());
    }

    @Test
    void promotingDepartmentToSiteSyncsUserSiteId() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String code = "DEPT-PROMOTE-" + suffix;
        MvcResult deptResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", SITE_ONE_ID,
                                "code", code,
                                "name", "待升级部门",
                                "orgType", "DEPARTMENT",
                                "sortOrder", 5,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long deptId = readBody(deptResult).path("data").path("id").asLong();
        long userId = createUser(adminToken, "promote_" + suffix, "Promote@123456", deptId, SITE_ONE_ID, List.of());

        // 部门升级为站点后，该组织下用户 site_id 应同步为新站点自身 ID
        mockMvc.perform(put("/api/system/orgs/" + deptId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", code,
                                "name", "升级站点",
                                "orgType", "SITE",
                                "sortOrder", 5,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orgType").value("SITE"));

        mockMvc.perform(get("/api/system/users/" + userId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(deptId));
    }

    @Test
    void orgHierarchyAndUserSiteConsistency() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();

        // 站点下不能再建站点
        mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", SITE_ONE_ID,
                                "code", "BAD-SITE-" + suffix,
                                "name", "非法站点",
                                "orgType", "SITE",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isBadRequest());

        // 集团下不能直接建部门
        mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "BAD-DEPT-" + suffix,
                                "name", "非法部门",
                                "orgType", "DEPARTMENT",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isBadRequest());

        // 嵌套部门能正确推导所属站点
        MvcResult nestedDeptResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 3,
                                "code", "NESTED-DEPT-" + suffix,
                                "name", "嵌套部门",
                                "orgType", "DEPARTMENT",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long nestedDeptId = readBody(nestedDeptResult).path("data").path("id").asLong();

        MvcResult userResult = mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", "nested_" + suffix,
                                "password", "Nested@123456",
                                "realName", "嵌套部门用户",
                                "orgId", nestedDeptId,
                                "roleIds", List.of()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(SITE_ONE_ID))
                .andReturn();
        long nestedUserId = readBody(userResult).path("data").path("id").asLong();

        // 新站点与用户：组织与站点不匹配时拒绝
        MvcResult newSiteResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "SITE-CONSIST-" + suffix,
                                "name", "一致性站点",
                                "orgType", "SITE",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long newSiteId = readBody(newSiteResult).path("data").path("id").asLong();

        mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", "mismatch_" + suffix,
                                "password", "Mismatch@123456",
                                "realName", "归属不一致用户",
                                "orgId", newSiteId,
                                "siteId", SITE_ONE_ID,
                                "roleIds", List.of()
                        ))))
                .andExpect(status().isBadRequest());

        createUser(adminToken, "site_consist_" + suffix, "Consist@123456", newSiteId, newSiteId, List.of());

        // 已被用户引用的站点不可修改类型
        mockMvc.perform(put("/api/system/orgs/" + newSiteId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "SITE-CONSIST-" + suffix,
                                "name", "一致性站点",
                                "orgType", "DEPARTMENT",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isBadRequest());

        // 更新用户时组织与站点不匹配同样拒绝
        mockMvc.perform(put("/api/system/users/" + nestedUserId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "realName", "嵌套部门用户",
                                "orgId", nestedDeptId,
                                "siteId", newSiteId,
                                "roleIds", List.of()
                        ))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void userManagerCannotOperateHigherPrivilegeOrAdminAccounts() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String password = "Manage@123456";

        long managerRoleId = createRole(adminToken, "USER_MGR2_" + suffix, "SITE", List.of(10, 11, 12, 13, 14));
        long higherRoleId = createRole(adminToken, "HIGHER_" + suffix, "SITE", List.of(20));
        long higherUserId = createUser(adminToken, "higher_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID,
                List.of(higherRoleId));
        long adminInSiteId = createUser(adminToken, "admininsite_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID,
                List.of(1L));
        createUser(adminToken, "mgr2_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of(managerRoleId));
        String managerToken = login("mgr2_" + suffix, password);

        // 不能重置同站更高权限账号密码
        mockMvc.perform(put("/api/system/users/" + higherUserId + "/password/reset")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", "Hacked@123456"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        // 不能编辑、停用、删除更高权限账号
        mockMvc.perform(put("/api/system/users/" + higherUserId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "realName", "被越权修改",
                                "orgId", SITE_ONE_ID,
                                "siteId", SITE_ONE_ID,
                                "roleIds", List.of()
                        ))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/system/users/" + higherUserId + "/status")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/system/users/" + higherUserId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isForbidden());

        // 不能重置同站拥有 ADMIN 角色的账号密码
        mockMvc.perform(put("/api/system/users/" + adminInSiteId + "/password/reset")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", "Hacked@123456"))))
                .andExpect(status().isForbidden());

        // 管理员不受该边界限制
        mockMvc.perform(put("/api/system/users/" + higherUserId + "/password/reset")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", "AdminReset@123456"))))
                .andExpect(status().isOk());
    }

    @Test
    void changePasswordAuditMasksOldAndNewPasswords() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String username = "pwd_audit_" + suffix;
        String oldPassword = "OldPwd@123456";
        String newPassword = "NewPwd@123456";
        createUser(adminToken, username, oldPassword, SITE_ONE_ID, SITE_ONE_ID, List.of());
        String userToken = login(username, oldPassword);

        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", bearer(userToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("oldPassword", oldPassword, "newPassword", newPassword))))
                .andExpect(status().isOk());

        MvcResult auditResult = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "修改密码")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        String auditBody = readBody(auditResult).toString();
        assertThat(auditBody).contains("******");
        assertThat(auditBody).doesNotContain(oldPassword);
        assertThat(auditBody).doesNotContain(newPassword);
    }

    @Test
    void loginLockoutIsScopedToClientIpAndDoesNotBlockOtherSources() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String username = "lock_ip_" + suffix;
        String password = "LockIp@123456";
        createUser(adminToken, username, password, SITE_ONE_ID, SITE_ONE_ID, List.of());

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(withCsrf(post("/api/auth/login"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", username, "password", "Wrong@123456"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isTooManyRequests());

        // 来自其他来源 IP 的正常登录不受影响，避免攻击者通过错误密码锁定他人账号
        MvcResult otherIpResult = mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .with(request -> {
                            request.setRemoteAddr("10.0.0.99");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readBody(otherIpResult).path("data").path("token").asText()).isNotBlank();
    }

    @Test
    void movingDepartmentToAnotherSiteSyncsUserSiteId() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();

        long targetSiteId = createOrg(adminToken, 1L, "SITE-MOVE-" + suffix, "目标站点", "SITE");
        long deptId = createOrg(adminToken, SITE_ONE_ID, "DEPT-MOVE-" + suffix, "待迁移部门", "DEPARTMENT");
        long nestedDeptId = createOrg(adminToken, deptId, "DEPT-NEST-" + suffix, "嵌套部门", "DEPARTMENT");
        long userInDeptId = createUser(adminToken, "move_dept_" + suffix, "Move@123456", deptId, SITE_ONE_ID, List.of());
        long userInNestedId = createUser(adminToken, "move_nest_" + suffix, "Move@123456", nestedDeptId, SITE_ONE_ID, List.of());

        mockMvc.perform(put("/api/system/orgs/" + deptId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", targetSiteId,
                                "code", "DEPT-MOVE-" + suffix,
                                "name", "待迁移部门",
                                "orgType", "DEPARTMENT",
                                "sortOrder", 1,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/system/users/" + userInDeptId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(targetSiteId));
        mockMvc.perform(get("/api/system/users/" + userInNestedId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(targetSiteId));
    }

    @Test
    void deletingSiteReferencedByAuditLogSucceeds() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String username = "site_del_" + suffix;
        long siteId = createOrg(adminToken, 1L, "SITE-DEL-" + suffix, "待删除站点", "SITE");
        long userId = createUser(adminToken, username, "Delete@123456", siteId, siteId, List.of());
        login(username, "Delete@123456");

        mockMvc.perform(delete("/api/system/users/" + userId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/system/orgs/" + siteId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
    }

    @Test
    void cookieSessionRequiresCsrfTokenForMutatingRequests() throws Exception {
        MvcResult loginResult = mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "admin", "password", "TestAdmin@123456"))))
                .andExpect(status().isOk())
                .andReturn();
        String token = readBody(loginResult).path("data").path("token").asText();
        Cookie authCookie = new Cookie("CP_ACCESS_TOKEN", token);

        // 仅携带会话 Cookie、无 CSRF 令牌的写请求应被拒绝
        mockMvc.perform(post("/api/auth/logout").cookie(authCookie))
                .andExpect(status().isForbidden());

        MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode csrfData = readBody(csrfResult).path("data");
        String csrfToken = csrfData.path("token").asText();
        String headerName = csrfData.path("headerName").asText();
        assertThat(csrfToken).isNotBlank();
        assertThat(headerName).isNotBlank();

        mockMvc.perform(post("/api/auth/logout")
                        .cookie(authCookie)
                        .cookie(new Cookie("XSRF-TOKEN", csrfToken))
                        .header(headerName, csrfToken))
                .andExpect(status().isOk());
    }

    @Test
    void legacyDefaultAdminPasswordIsInvalidated() throws Exception {
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "admin", "password", "Admin@123456"))))
                .andExpect(status().isUnauthorized());
    }

    private long createOrg(String adminToken, long parentId, String code, String name, String orgType)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", parentId,
                                "code", code,
                                "name", name,
                                "orgType", orgType,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private int adminRolePermissionCount(String adminToken) throws Exception {
        MvcResult rolesResult = mockMvc.perform(get("/api/system/roles")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode roles = readBody(rolesResult).path("data");
        for (JsonNode role : roles) {
            if ("ADMIN".equals(role.path("code").asText())) {
                return role.path("permissionIds").size();
            }
        }
        return 0;
    }

    private long createRole(String adminToken, String code, String dataScope, List<Integer> permissionIds)
            throws Exception {
        List<Integer> ids = new ArrayList<>(permissionIds);
        MvcResult result = mockMvc.perform(post("/api/system/roles")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", code,
                                "name", code,
                                "dataScope", dataScope,
                                "status", "ENABLED",
                                "permissionIds", ids
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createUser(String adminToken, String username, String password, long orgId, long siteId,
                            List<Long> roleIds) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", password,
                                "realName", username,
                                "orgId", orgId,
                                "siteId", siteId,
                                "roleIds", roleIds
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }
}
