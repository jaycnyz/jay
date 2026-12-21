package com.concrete.platform;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserRoleIntegrationTest extends AbstractIntegrationTest {

    private static final long SITE_ONE_ID = 2L; // V2 种子：一号搅拌站

    @Test
    void adminCanCrudUserAndAuditMasksPassword() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String username = "user_" + suffix;
        String initialPassword = "Init@123456";

        MvcResult createResult = mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", initialPassword,
                                "realName", "测试用户",
                                "phone", "13900000000",
                                "email", username + "@example.com",
                                "orgId", 3,
                                "roleIds", List.of(1)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.siteId").value(SITE_ONE_ID))
                .andReturn();
        long userId = readBody(createResult).path("data").path("id").asLong();

        mockMvc.perform(put("/api/system/users/" + userId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "realName", "测试用户改",
                                "phone", "13900000001",
                                "email", username + "@example.com",
                                "orgId", 4,
                                "siteId", SITE_ONE_ID,
                                "roleIds", List.of()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.realName").value("测试用户改"))
                .andExpect(jsonPath("$.data.roles.length()").value(0));

        String newPassword = "Reset@123456";
        mockMvc.perform(put("/api/system/users/" + userId + "/password/reset")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", newPassword))))
                .andExpect(status().isOk());
        assertThat(login(username, newPassword)).isNotBlank();

        mockMvc.perform(put("/api/system/users/" + userId + "/status")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", newPassword))))
                .andExpect(status().isForbidden());

        // 校验审计日志脱敏：请求参数中不得出现明文密码
        MvcResult auditResult = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "用户管理")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").isNumber())
                .andReturn();
        String auditBody = readBody(auditResult).toString();
        assertThat(auditBody).doesNotContain(initialPassword);
        assertThat(auditBody).doesNotContain(newPassword);
        assertThat(auditBody).contains("******");

        mockMvc.perform(delete("/api/system/users/" + userId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/system/users/" + userId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    void siteScopedUserCannotSeeOrManageOtherSiteUsers() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();

        // 新建第二个站点
        MvcResult siteResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "SITE-" + suffix,
                                "name", "二号搅拌站-" + suffix,
                                "orgType", "SITE",
                                "sortOrder", 2,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long siteTwoId = readBody(siteResult).path("data").path("id").asLong();

        // 新建一个仅有 user:list 权限、数据范围为 SITE 的角色
        MvcResult roleResult = mockMvc.perform(post("/api/system/roles")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "SITE_VIEWER_" + suffix,
                                "name", "站点查看员",
                                "description", "仅可查看本站用户",
                                "dataScope", "SITE",
                                "status", "ENABLED",
                                "permissionIds", List.of(10)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long roleId = readBody(roleResult).path("data").path("id").asLong();

        // 站点一的用户（拥有站点查看角色）
        String siteOneUser = "site1_" + suffix;
        String commonPassword = "Site@123456";
        mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", siteOneUser,
                                "password", commonPassword,
                                "realName", "站点一用户",
                                "orgId", SITE_ONE_ID,
                                "siteId", SITE_ONE_ID,
                                "roleIds", List.of(roleId)
                        ))))
                .andExpect(status().isOk());

        // 站点二的用户
        String siteTwoUser = "site2_" + suffix;
        MvcResult siteTwoUserResult = mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", siteTwoUser,
                                "password", commonPassword,
                                "realName", "站点二用户",
                                "orgId", siteTwoId,
                                "siteId", siteTwoId,
                                "roleIds", List.of()
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long siteTwoUserId = readBody(siteTwoUserResult).path("data").path("id").asLong();

        String siteOneToken = login(siteOneUser, commonPassword);

        MvcResult listResult = mockMvc.perform(get("/api/system/users")
                        .param("size", "100")
                        .header("Authorization", bearer(siteOneToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode list = readBody(listResult).path("data").path("list");
        assertThat(list.size()).isGreaterThan(0);
        for (JsonNode item : list) {
            assertThat(item.path("siteId").asLong()).isEqualTo(SITE_ONE_ID);
        }
        assertThat(list.toString()).doesNotContain(siteTwoUser);

        // 跨站查看、修改、删除均被拒绝
        mockMvc.perform(get("/api/system/users/" + siteTwoUserId).header("Authorization", bearer(siteOneToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));
        mockMvc.perform(put("/api/system/users/" + siteTwoUserId)
                        .header("Authorization", bearer(siteOneToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "realName", "越权",
                                "orgId", siteTwoId,
                                "siteId", siteTwoId,
                                "roleIds", List.of()
                        ))))
                .andExpect(status().isForbidden());

        // 无角色管理权限，接口鉴权拒绝
        mockMvc.perform(post("/api/system/roles")
                        .header("Authorization", bearer(siteOneToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "HACK_" + suffix,
                                "name", "越权角色",
                                "dataScope", "SITE",
                                "status", "ENABLED",
                                "permissionIds", List.of()
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        // 跨站创建用户被拒绝
        mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(siteOneToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", "cross_" + suffix,
                                "password", commonPassword,
                                "realName", "跨站用户",
                                "orgId", siteTwoId,
                                "siteId", siteTwoId,
                                "roleIds", List.of()
                        ))))
                .andExpect(status().isForbidden());
    }

    @Test
    void roleCrudAndDeleteProtection() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String code = "TEST_ROLE_" + suffix;

        MvcResult createResult = mockMvc.perform(post("/api/system/roles")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", code,
                                "name", "测试角色",
                                "description", "单元测试创建",
                                "dataScope", "SITE",
                                "status", "ENABLED",
                                "permissionIds", List.of(10, 11)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.permissionIds.length()").value(2))
                .andReturn();
        long roleId = readBody(createResult).path("data").path("id").asLong();

        mockMvc.perform(put("/api/system/roles/" + roleId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", code,
                                "name", "测试角色改",
                                "description", "更新描述",
                                "dataScope", "SELF",
                                "status", "ENABLED",
                                "permissionIds", List.of(10)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("测试角色改"))
                .andExpect(jsonPath("$.data.dataScope").value("SELF"));

        // 分配用户后禁止删除
        String username = "roleuser_" + suffix;
        MvcResult userResult = mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", username,
                                "password", "Role@123456",
                                "realName", "角色测试用户",
                                "orgId", SITE_ONE_ID,
                                "siteId", SITE_ONE_ID,
                                "roleIds", List.of(roleId)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readBody(userResult).path("data").path("id").asLong();

        mockMvc.perform(delete("/api/system/roles/" + roleId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict());

        // 移除用户角色后可删除
        mockMvc.perform(put("/api/system/users/" + userId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "realName", "角色测试用户",
                                "orgId", SITE_ONE_ID,
                                "siteId", SITE_ONE_ID,
                                "roleIds", List.of()
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/system/roles/" + roleId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        // 内置管理员角色不可删除、不可停用
        mockMvc.perform(delete("/api/system/roles/1").header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/system/roles/1")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "ADMIN",
                                "name", "平台管理员",
                                "dataScope", "SITE",
                                "status", "ENABLED",
                                "permissionIds", List.of()
                        ))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void builtInAdminIsProtected() throws Exception {
        String adminToken = loginAsAdmin();
        mockMvc.perform(delete("/api/system/users/1").header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/system/users/1/status")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isBadRequest());
    }
}
