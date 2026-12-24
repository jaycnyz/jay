package com.concrete.platform;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrgDictIntegrationTest extends AbstractIntegrationTest {

    @Test
    void orgTreeContainsSeedHierarchy() throws Exception {
        String adminToken = loginAsAdmin();
        MvcResult treeResult = mockMvc.perform(get("/api/system/orgs/tree").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode tree = readBody(treeResult).path("data");
        assertThat(tree.get(0).path("orgType").asText()).isEqualTo("GROUP");
        JsonNode seedSite = null;
        for (JsonNode site : tree.get(0).path("children")) {
            if ("SITE-001".equals(site.path("code").asText())) {
                seedSite = site;
            }
        }
        assertThat(seedSite).isNotNull();
        assertThat(seedSite.path("orgType").asText()).isEqualTo("SITE");
        assertThat(seedSite.path("children").size()).isEqualTo(2);

        MvcResult optionsResult = mockMvc.perform(get("/api/system/orgs/options").param("orgType", "SITE")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode options = readBody(optionsResult).path("data");
        boolean hasSeedSite = false;
        for (JsonNode option : options) {
            if ("SITE-001".equals(option.path("code").asText())) {
                hasSeedSite = true;
            }
        }
        assertThat(hasSeedSite).isTrue();
    }

    @Test
    void orgCrudAndDeleteProtection() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();

        MvcResult siteResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "SITE-CRUD-" + suffix,
                                "name", "CRUD 站点",
                                "orgType", "SITE",
                                "sortOrder", 9,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long siteId = readBody(siteResult).path("data").path("id").asLong();

        MvcResult deptResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", siteId,
                                "code", "DEPT-CRUD-" + suffix,
                                "name", "CRUD 部门",
                                "orgType", "DEPARTMENT",
                                "sortOrder", 1,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long deptId = readBody(deptResult).path("data").path("id").asLong();

        mockMvc.perform(put("/api/system/orgs/" + deptId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", siteId,
                                "code", "DEPT-CRUD-" + suffix,
                                "name", "CRUD 部门改",
                                "orgType", "DEPARTMENT",
                                "sortOrder", 2,
                                "status", "ENABLED",
                                "remark", "更新备注"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("CRUD 部门改"));

        // 父节点不能设置为自己的子节点
        mockMvc.perform(put("/api/system/orgs/" + siteId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", deptId,
                                "code", "SITE-CRUD-" + suffix,
                                "name", "CRUD 站点",
                                "orgType", "SITE",
                                "sortOrder", 9,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isBadRequest());

        // 存在下级时不允许删除父节点
        mockMvc.perform(delete("/api/system/orgs/" + siteId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/system/orgs/" + deptId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/system/orgs/" + siteId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
    }

    @Test
    void dictTypeAndItemCrud() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String typeCode = "test_dict_" + suffix;

        MvcResult typeResult = mockMvc.perform(post("/api/system/dict-types")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", typeCode,
                                "name", "测试字典",
                                "status", "ENABLED",
                                "remark", "集成测试"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value(typeCode))
                .andReturn();
        long typeId = readBody(typeResult).path("data").path("id").asLong();

        MvcResult itemResult = mockMvc.perform(post("/api/system/dict-types/" + typeId + "/items")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "label", "选项一",
                                "value", "OPT_1",
                                "sortOrder", 1,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long itemId = readBody(itemResult).path("data").path("id").asLong();

        // 同类型下字典值唯一
        mockMvc.perform(post("/api/system/dict-types/" + typeId + "/items")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("label", "重复", "value", "OPT_1", "sortOrder", 2, "status", "ENABLED"))))
                .andExpect(status().isConflict());

        // 停用项不在业务查询接口返回
        mockMvc.perform(put("/api/system/dict-items/" + itemId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "label", "选项一改",
                                "value", "OPT_1",
                                "sortOrder", 3,
                                "status", "DISABLED"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISABLED"));

        MvcResult enabledResult = mockMvc.perform(get("/api/system/dicts/" + typeCode + "/items")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readBody(enabledResult).path("data").size()).isZero();

        mockMvc.perform(put("/api/system/dict-items/" + itemId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "label", "选项一改",
                                "value", "OPT_1",
                                "sortOrder", 3,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk());

        MvcResult enabledResult2 = mockMvc.perform(get("/api/system/dicts/" + typeCode + "/items")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = readBody(enabledResult2).path("data");
        assertThat(data.size()).isEqualTo(1);
        assertThat(data.get(0).path("label").asText()).isEqualTo("选项一改");

        // 删除字典类型，其字典项级联删除
        mockMvc.perform(delete("/api/system/dict-types/" + typeId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/system/dicts/" + typeCode + "/items")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    void auditLogPaginationAndFilter() throws Exception {
        String adminToken = loginAsAdmin();
        mockMvc.perform(get("/api/system/audit-logs")
                        .param("page", "1")
                        .param("size", "5")
                        .param("module", "认证")
                        .param("result", "SUCCESS")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(5))
                .andExpect(jsonPath("$.data.list").isArray());
    }
}
