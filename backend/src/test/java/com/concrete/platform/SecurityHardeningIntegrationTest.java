package com.concrete.platform;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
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
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", username, "password", "Wrong@123456"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login")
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
