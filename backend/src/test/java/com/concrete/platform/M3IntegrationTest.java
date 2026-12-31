package com.concrete.platform;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class M3IntegrationTest extends AbstractIntegrationTest {

    private static final long SITE_ONE_ID = 2L;

    @Test
    void recipeVersionWorkflowAndAudit() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String code = "REC-" + suffix;
        List<Map<String, Object>> items = List.of(
                item("水泥", "CEMENT", "P.O42.5", 300, 0, 1),
                item("砂", "SAND", "中砂", 750, 5, 2),
                item("水", "WATER", null, 160, 0, 0)
        );
        JsonNode created = createRecipe(adminToken, code, null, "C30", "180±20mm", "P6", items, "初版");
        long recipeId = created.path("recipe").path("id").asLong();
        long version1Id = created.path("versions").get(0).path("id").asLong();
        assertThat(created.path("recipe").path("status").asText()).isEqualTo("ENABLED");
        assertThat(created.path("versions").get(0).path("versionNo").asInt()).isEqualTo(1);
        assertThat(created.path("versions").get(0).path("status").asText()).isEqualTo("DRAFT");
        assertThat(created.path("versions").get(0).path("items").size()).isEqualTo(3);

        mockMvc.perform(get("/api/m3/recipes")
                        .param("keyword", code)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].strengthGrade").value("C30"))
                .andExpect(jsonPath("$.data.list[0].latestVersionNo").value(1));
        mockMvc.perform(get("/api/m3/recipes/options").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == '" + code + "')]").isNotEmpty());

        // 基础信息编辑
        mockMvc.perform(put("/api/m3/recipes/" + recipeId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "name", "C30 泵送改",
                                "strengthGrade", "C30",
                                "slump", "180±20mm",
                                "impermeabilityGrade", "P6",
                                "usageScenario", "地下室底板",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recipe.name").value("C30 泵送改"));

        // 草稿版本保留同材料名称更新明细（不应触发唯一约束冲突）
        mockMvc.perform(put("/api/m3/recipe-versions/" + version1Id)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "changeNote", "初版调整",
                                "items", List.of(
                                        item("水泥", "CEMENT", "P.O42.5", 310, 0, 1),
                                        item("砂", "SAND", "中砂", 760, 5, 2),
                                        item("水", "WATER", null, 160, 0, 0)
                                )
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versions[0].items.length()").value(3));

        // 提交→待审；待审期间不可编辑/覆盖
        mockMvc.perform(post("/api/m3/recipe-versions/" + version1Id + "/submit")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versions[0].status").value("PENDING_REVIEW"));
        mockMvc.perform(put("/api/m3/recipe-versions/" + version1Id)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("items", List.of(item("水泥", "CEMENT", null, 320, 0, 1))))))
                .andExpect(status().isBadRequest());

        // 审批生效
        mockMvc.perform(post("/api/m3/recipe-versions/" + version1Id + "/approve")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("comment", "同意生效"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versions[0].status").value("EFFECTIVE"))
                .andExpect(jsonPath("$.data.versions[0].effectiveAt").isNotEmpty());

        // 已生效版本不可覆盖
        mockMvc.perform(put("/api/m3/recipe-versions/" + version1Id)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("items", List.of(item("水泥", "CEMENT", null, 330, 0, 1))))))
                .andExpect(status().isBadRequest());

        // 新建版本（复制上一版本明细）、编辑、提交、驳回、再提交、生效 → 旧版本自动失效
        MvcResult v2Result = mockMvc.perform(post("/api/m3/recipes/" + recipeId + "/versions")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("changeNote", "调整砂率"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versions.length()").value(2))
                .andReturn();
        JsonNode v2Data = readBody(v2Result).path("data");
        long version2Id = v2Data.path("versions").get(0).path("id").asLong();
        assertThat(v2Data.path("versions").get(0).path("versionNo").asInt()).isEqualTo(2);
        assertThat(v2Data.path("versions").get(0).path("items").size()).isEqualTo(3);

        mockMvc.perform(put("/api/m3/recipe-versions/" + version2Id)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "changeNote", "砂率调整至 42%",
                                "items", List.of(
                                        item("水泥", "CEMENT", "P.O42.5", 310, 0, 1),
                                        item("砂", "SAND", "中砂", 780, 5, 2),
                                        item("水", "WATER", null, 155, 0, 0)
                                )
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/m3/recipe-versions/" + version2Id + "/submit")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/m3/recipe-versions/" + version2Id + "/reject")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("comment", "砂率需复核"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versions[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.data.versions[0].reviewComment").value("砂率需复核"));
        mockMvc.perform(post("/api/m3/recipe-versions/" + version2Id + "/submit")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        MvcResult approved = mockMvc.perform(post("/api/m3/recipe-versions/" + version2Id + "/approve")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versions[0].status").value("EFFECTIVE"))
                .andExpect(jsonPath("$.data.versions[1].status").value("EXPIRED"))
                .andReturn();
        JsonNode versions = readBody(approved).path("data").path("versions");
        assertThat(versions.get(1).path("expiredAt").isNull()).isFalse();
        // V1 历史明细仍保留（砂 760），未被 V2 覆盖
        JsonNode v1Items = versions.get(1).path("items");
        assertThat(v1Items.toString()).contains("760");

        // 失效
        mockMvc.perform(post("/api/m3/recipe-versions/" + version2Id + "/expire")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versions[0].status").value("EXPIRED"));

        // 审计：生效/失效/驳回
        MvcResult audit = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "配方管理")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        String auditBody = readBody(audit).toString();
        assertThat(auditBody).contains("配方版本生效");
        assertThat(auditBody).contains("配方版本失效");
        assertThat(auditBody).contains("配方版本驳回");
    }

    @Test
    void trialApplicationAndConclusion() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        JsonNode created = createRecipe(adminToken, "REC-TM-" + suffix, null, "C30", "180±20mm", null,
                List.of(item("水泥", "CEMENT", null, 300, 0, 1)), "试配用");
        long recipeId = created.path("recipe").path("id").asLong();
        long versionId = created.path("versions").get(0).path("id").asLong();
        submitAndApprove(adminToken, versionId);

        MvcResult trialResult = mockMvc.perform(post("/api/m3/trials")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipeId", recipeId,
                                "versionId", versionId,
                                "trialDate", "2026-12-20",
                                "materialBatches", "水泥批次 C-001；砂批次 S-002",
                                "remark", "首次试配"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.trialNo").isNotEmpty())
                .andExpect(jsonPath("$.data.recipeName").value("REC-TM-" + suffix))
                .andExpect(jsonPath("$.data.versionNo").value(1))
                .andExpect(jsonPath("$.data.conclusion").value("PENDING"))
                .andReturn();
        long trialId = readBody(trialResult).path("data").path("id").asLong();

        mockMvc.perform(get("/api/m3/trials")
                        .param("recipeId", String.valueOf(recipeId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(post("/api/m3/trials/" + trialId + "/conclusion")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "slump", "185mm",
                                "strength7d", 28.5,
                                "strength28d", 38.2,
                                "conclusion", "PASS",
                                "remark", "7d/28d 强度满足要求"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conclusion").value("PASS"))
                .andExpect(jsonPath("$.data.slump").value("185mm"))
                .andExpect(jsonPath("$.data.strength7d").value(28.5))
                .andExpect(jsonPath("$.data.strength28d").value(38.2));

        // 结论不可重复录入
        mockMvc.perform(post("/api/m3/trials/" + trialId + "/conclusion")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("conclusion", "FAIL"))))
                .andExpect(status().isBadRequest());

        // 不通过结论
        MvcResult failedTrial = mockMvc.perform(post("/api/m3/trials")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipeId", recipeId,
                                "versionId", versionId,
                                "trialDate", "2026-12-21"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long failedTrialId = readBody(failedTrial).path("data").path("id").asLong();
        mockMvc.perform(post("/api/m3/trials/" + failedTrialId + "/conclusion")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "strength7d", 20.0,
                                "strength28d", 30.0,
                                "conclusion", "FAIL",
                                "remark", "28d 强度偏低"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conclusion").value("FAIL"));

        // 版本不属于所选配方
        JsonNode other = createRecipe(adminToken, "REC-TM2-" + suffix, null, "C35", "180±20mm", null,
                List.of(item("水泥", "CEMENT", null, 320, 0, 1)), "其他配方");
        mockMvc.perform(post("/api/m3/trials")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipeId", recipeId,
                                "versionId", other.path("versions").get(0).path("id").asLong(),
                                "trialDate", "2026-12-21"
                        ))))
                .andExpect(status().isBadRequest());

        // 试配结论进审计
        MvcResult audit = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "试配管理")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        String auditBody = readBody(audit).toString();
        assertThat(auditBody).contains("试配结论");
        assertThat(auditBody).contains("PASS");
        assertThat(auditBody).contains("FAIL");
    }

    @Test
    void conversionAndMaterialCostCalculation() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        createPrice(adminToken, "水泥-" + suffix, "CEMENT", 400, null);
        createPrice(adminToken, "砂-" + suffix, "SAND", 100, null);
        createPrice(adminToken, "碎石-" + suffix, "STONE", 90, null);
        createPrice(adminToken, "水-" + suffix, "WATER", 4, null);
        createPrice(adminToken, "减水剂-" + suffix, "ADMIXTURE", 2000, null);

        List<Map<String, Object>> items = List.of(
                item("水泥-" + suffix, "CEMENT", null, 300, 0, 1),
                item("砂-" + suffix, "SAND", null, 750, 5, 2),
                item("碎石-" + suffix, "STONE", null, 1050, 1, 2),
                item("水-" + suffix, "WATER", null, 160, 0, 0),
                item("减水剂-" + suffix, "ADMIXTURE", null, 6, 0, 1)
        );
        JsonNode created = createRecipe(adminToken, "REC-CV-" + suffix, null, "C30", "180±20mm", "P6",
                items, "换算用");
        long versionId = created.path("versions").get(0).path("id").asLong();
        submitAndApprove(adminToken, versionId);

        MvcResult conversionResult = mockMvc.perform(post("/api/m3/conversion/" + versionId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("volume", 10))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(5))
                .andReturn();
        JsonNode data = readBody(conversionResult).path("data");
        Map<String, JsonNode> byName = new HashMap<>();
        data.path("items").forEach(i -> byName.put(i.path("materialName").asText(), i));

        // 砂含水率 5%、碎石含水率 1%：施工用水 = 160 - 37.5 - 10.5 = 112
        JsonNode sand = byName.get("砂-" + suffix);
        assertThat(sand.path("constructionDosage").asDouble()).isEqualTo(787.5);
        assertThat(sand.path("dosageWithLoss").asDouble()).isEqualTo(803.25);
        assertThat(sand.path("totalDosage").asDouble()).isEqualTo(8032.5);
        // 成本口径：理论用量 × (1 + 损耗率) ÷ 1000 × 参考单价（元/吨）
        assertThat(sand.path("costPerM3").asDouble()).isEqualTo(76.5);
        JsonNode stone = byName.get("碎石-" + suffix);
        assertThat(stone.path("constructionDosage").asDouble()).isEqualTo(1060.5);
        assertThat(stone.path("dosageWithLoss").asDouble()).isEqualTo(1081.71);
        assertThat(stone.path("totalDosage").asDouble()).isEqualTo(10817.1);
        assertThat(stone.path("costPerM3").asDouble()).isEqualTo(96.39);
        JsonNode cement = byName.get("水泥-" + suffix);
        assertThat(cement.path("dosageWithLoss").asDouble()).isEqualTo(303.0);
        assertThat(cement.path("totalDosage").asDouble()).isEqualTo(3030.0);
        assertThat(cement.path("costPerM3").asDouble()).isEqualTo(121.2);
        JsonNode water = byName.get("水-" + suffix);
        assertThat(water.path("constructionDosage").asDouble()).isEqualTo(112.0);
        assertThat(water.path("totalDosage").asDouble()).isEqualTo(1120.0);
        assertThat(water.path("costPerM3").asDouble()).isEqualTo(0.64);
        JsonNode admixture = byName.get("减水剂-" + suffix);
        assertThat(admixture.path("dosageWithLoss").asDouble()).isEqualTo(6.06);
        assertThat(admixture.path("totalDosage").asDouble()).isEqualTo(60.6);
        assertThat(admixture.path("costPerM3").asDouble()).isEqualTo(12.12);

        assertThat(data.path("totalCostPerM3").asDouble()).isEqualTo(306.85);
        assertThat(data.path("totalCost").asDouble()).isEqualTo(3068.5);
        assertThat(data.path("missingPriceMaterials").size()).isZero();

        // 独立成本测算接口一致
        mockMvc.perform(get("/api/m3/conversion/" + versionId + "/cost")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCostPerM3").value(306.85))
                .andExpect(jsonPath("$.data.items.length()").value(5));

        // 含水率临时覆盖：砂含水率改为 10% → 砂施工用量 825，施工用水 160-75-10.5=74.5
        MvcResult overrideResult = mockMvc.perform(post("/api/m3/conversion/" + versionId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "volume", 1,
                                "moistureOverrides", List.of(Map.of("materialName", "砂-" + suffix, "moistureContent", 10))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode overrideData = readBody(overrideResult).path("data");
        Map<String, JsonNode> overrideByName = new HashMap<>();
        overrideData.path("items").forEach(i -> overrideByName.put(i.path("materialName").asText(), i));
        assertThat(overrideByName.get("砂-" + suffix).path("constructionDosage").asDouble()).isEqualTo(825.0);
        assertThat(overrideByName.get("水-" + suffix).path("constructionDosage").asDouble()).isEqualTo(74.5);

        // 未维护参考单价的材料提示
        JsonNode missingPriceRecipe = createRecipe(adminToken, "REC-MP-" + suffix, null, "C30", "180±20mm", null,
                List.of(item("粉煤灰-" + suffix, "MINERAL", null, 50, 0, 1)), "缺单价");
        long missingVersionId = missingPriceRecipe.path("versions").get(0).path("id").asLong();
        mockMvc.perform(post("/api/m3/conversion/" + missingVersionId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("volume", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.missingPriceMaterials[0]").value("粉煤灰-" + suffix))
                .andExpect(jsonPath("$.data.totalCostPerM3").value(0.0));

        // 含水率折算后施工用水量为负 → 拒绝
        JsonNode negativeRecipe = createRecipe(adminToken, "REC-NEG-" + suffix, null, "C30", "180±20mm", null,
                List.of(item("砂-" + suffix + "-neg", "SAND", null, 750, 5, 2),
                        item("水-" + suffix + "-neg", "WATER", null, 30, 0, 0)), "负用水量");
        long negativeVersionId = negativeRecipe.path("versions").get(0).path("id").asLong();
        mockMvc.perform(post("/api/m3/conversion/" + negativeVersionId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("volume", 1))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void materialPriceMaintenanceAndAudit() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String name = "矿粉-" + suffix;
        MvcResult createResult = mockMvc.perform(post("/api/m3/material-prices")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "materialName", name,
                                "materialCode", "MIN-001",
                                "materialType", "MINERAL",
                                "unitPrice", 200,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.materialName").value(name))
                .andExpect(jsonPath("$.data.unitPrice").value(200.0))
                .andReturn();
        long priceId = readBody(createResult).path("data").path("id").asLong();

        mockMvc.perform(post("/api/m3/material-prices")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("materialName", name, "unitPrice", 210))))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/m3/material-prices/" + priceId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "materialName", name,
                                "materialCode", "MIN-001",
                                "materialType", "MINERAL",
                                "unitPrice", 220,
                                "status", "ENABLED",
                                "remark", "价格调整"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unitPrice").value(220.0));

        mockMvc.perform(get("/api/m3/material-prices")
                        .param("keyword", name)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        MvcResult audit = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "材料单价")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        String auditBody = readBody(audit).toString();
        assertThat(auditBody).contains("调整材料单价");
        assertThat(auditBody).contains(name);
    }

    @Test
    void approvalPermissionAndSiteIsolation() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String password = "M3@123456";

        MvcResult orgResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "SITE-M3-" + suffix,
                                "name", "M3 二号站",
                                "orgType", "SITE",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long siteTwoId = readBody(orgResult).path("data").path("id").asLong();

        // 站点二配方与材料单价
        JsonNode siteTwoRecipe = createRecipe(adminToken, "REC-S2-" + suffix, siteTwoId, "C30", "180±20mm", null,
                List.of(item("水泥", "CEMENT", null, 300, 0, 1)), "二号站配方");
        long siteTwoRecipeId = siteTwoRecipe.path("recipe").path("id").asLong();
        long siteTwoVersionId = siteTwoRecipe.path("versions").get(0).path("id").asLong();
        createPrice(adminToken, "二号站水泥-" + suffix, "CEMENT", 410, siteTwoId);

        // 站点用户：无审批权限
        long siteRoleId = createRole(adminToken, "M3_SITE_" + suffix, "SITE",
                List.of(310, 311, 312, 313, 315, 320, 321, 322, 330, 340, 341, 342));
        createUser(adminToken, "m3site_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of(siteRoleId));
        String siteToken = login("m3site_" + suffix, password);

        // 站点隔离
        mockMvc.perform(get("/api/m3/recipes")
                        .param("size", "100")
                        .header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[?(@.code == 'REC-S2-" + suffix + "')]").isEmpty());
        mockMvc.perform(get("/api/m3/recipes/options").header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == 'REC-S2-" + suffix + "')]").isEmpty());
        mockMvc.perform(get("/api/m3/recipes/" + siteTwoRecipeId).header("Authorization", bearer(siteToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/m3/conversion/" + siteTwoVersionId)
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("volume", 1))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/m3/material-prices")
                        .param("keyword", "二号站水泥-" + suffix)
                        .header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(recipePayload("REC-X-" + suffix, siteTwoId, "越权配方",
                                List.of(item("水泥", "CEMENT", null, 300, 0, 1))))))
                .andExpect(status().isForbidden());

        // 站点用户创建配方自动归属本站
        MvcResult ownResult = mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(recipePayload("REC-OWN-" + suffix, null, "本站配方",
                                List.of(item("水泥", "CEMENT", null, 300, 0, 1))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recipe.siteId").value(SITE_ONE_ID))
                .andReturn();
        long ownRecipeId = readBody(ownResult).path("data").path("recipe").path("id").asLong();
        long ownVersionId = readBody(ownResult).path("data").path("versions").get(0).path("id").asLong();
        mockMvc.perform(post("/api/m3/recipe-versions/" + ownVersionId + "/submit")
                        .header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk());

        // 无 m3:recipe:approve 权限不能审批
        mockMvc.perform(post("/api/m3/recipe-versions/" + ownVersionId + "/approve")
                        .header("Authorization", bearer(siteToken)))
                .andExpect(status().isForbidden());

        // 审批角色可配置：授予 m3:recipe:approve 权限点的角色即可审批
        long approverRoleId = createRole(adminToken, "M3_APPROVER_" + suffix, "SITE", List.of(310, 314));
        createUser(adminToken, "m3approver_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of(approverRoleId));
        String approverToken = login("m3approver_" + suffix, password);
        mockMvc.perform(post("/api/m3/recipe-versions/" + ownVersionId + "/approve")
                        .header("Authorization", bearer(approverToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("comment", "权限点审批通过"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versions[0].status").value("EFFECTIVE"));

        // 无 M3 权限账号访问被拒绝
        createUser(adminToken, "m3none_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of());
        String noPermToken = login("m3none_" + suffix, password);
        mockMvc.perform(get("/api/m3/recipes").header("Authorization", bearer(noPermToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));
        assertThat(siteTwoRecipeId).isPositive();
        assertThat(ownRecipeId).isPositive();
    }

    @Test
    void concurrentVersionStateTransitionsAreSerialized() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        JsonNode created = createRecipe(adminToken, "REC-CV-" + suffix, null, "C30", "180±20mm", null,
                List.of(item("水泥", "CEMENT", null, 300, 0, 0)), "并发版本");
        long versionId = created.path("versions").get(0).path("id").asLong();

        // 6 并发提交同一草稿版本：仅 1 次成功，其余状态已变化被拒
        List<Callable<Integer>> submitTasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            submitTasks.add(() -> mockMvc.perform(post("/api/m3/recipe-versions/" + versionId + "/submit")
                            .header("Authorization", bearer(adminToken)))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> submitStatuses = runConcurrently(submitTasks);
        assertThat(submitStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(submitStatuses.stream().filter(s -> s == 400).count()).isEqualTo(5);

        // 6 并发审批同一待审版本：仅 1 次成功，其余已生效被拒
        List<Callable<Integer>> approveTasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            approveTasks.add(() -> mockMvc.perform(post("/api/m3/recipe-versions/" + versionId + "/approve")
                            .header("Authorization", bearer(adminToken)))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> approveStatuses = runConcurrently(approveTasks);
        assertThat(approveStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(approveStatuses.stream().filter(s -> s == 400).count()).isEqualTo(5);
        MvcResult detail = mockMvc.perform(get("/api/m3/recipes/" + created.path("recipe").path("id").asLong())
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readBody(detail).path("data").path("versions").get(0).path("status").asText())
                .isEqualTo("EFFECTIVE");
    }

    @Test
    void concurrentApproveV2AndExpireV1DoNotDeadlock() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();

        // 多轮复现：V1 已生效、V2 待审，并发执行「审批 V2」与「失效 V1」，不得出现死锁 500
        for (int round = 0; round < 3; round++) {
            JsonNode created = createRecipe(adminToken, "REC-DL-" + suffix + "-" + round, null, "C30", "180±20mm",
                    null, List.of(item("水泥", "CEMENT", null, 300, 0, 0)), "并发死锁");
            long recipeId = created.path("recipe").path("id").asLong();
            long v1Id = created.path("versions").get(0).path("id").asLong();
            submitAndApprove(adminToken, v1Id);

            MvcResult v2Result = mockMvc.perform(post("/api/m3/recipes/" + recipeId + "/versions")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "changeNote", "V2 待审",
                                    "items", List.of(item("水泥", "CEMENT", null, 310, 0, 0))
                            ))))
                    .andExpect(status().isOk())
                    .andReturn();
            long v2Id = 0;
            for (JsonNode version : readBody(v2Result).path("data").path("versions")) {
                if (version.path("versionNo").asInt() == 2) {
                    v2Id = version.path("id").asLong();
                }
            }
            assertThat(v2Id).isPositive();
            final long v2VersionId = v2Id;
            mockMvc.perform(post("/api/m3/recipe-versions/" + v2VersionId + "/submit")
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk());

            List<Callable<Integer>> tasks = List.of(
                    () -> mockMvc.perform(post("/api/m3/recipe-versions/" + v2VersionId + "/approve")
                                    .header("Authorization", bearer(adminToken)))
                            .andReturn().getResponse().getStatus(),
                    () -> mockMvc.perform(post("/api/m3/recipe-versions/" + v1Id + "/expire")
                                    .header("Authorization", bearer(adminToken)))
                            .andReturn().getResponse().getStatus()
            );
            List<Integer> statuses = runConcurrently(tasks);
            assertThat(statuses).doesNotContain(500);
            // 审批 V2 一定成功；失效 V1 若先执行则成功，否则因 V1 已被审批流程置为失效返回 400
            assertThat(statuses.get(0)).isEqualTo(200);
            assertThat(statuses.get(1)).isIn(200, 400);

            MvcResult detail = mockMvc.perform(get("/api/m3/recipes/" + recipeId)
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andReturn();
            String v1Status = null;
            String v2Status = null;
            for (JsonNode version : readBody(detail).path("data").path("versions")) {
                if (version.path("id").asLong() == v1Id) {
                    v1Status = version.path("status").asText();
                }
                if (version.path("id").asLong() == v2Id) {
                    v2Status = version.path("status").asText();
                }
            }
            assertThat(v1Status).isEqualTo("EXPIRED");
            assertThat(v2Status).isEqualTo("EFFECTIVE");
        }
    }

    @Test
    void concurrentTrialConclusionIsRecordedOnce() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        JsonNode created = createRecipe(adminToken, "REC-CT-" + suffix, null, "C30", "180±20mm", null,
                List.of(item("水泥", "CEMENT", null, 300, 0, 0)), "并发试配");
        long recipeId = created.path("recipe").path("id").asLong();
        long versionId = created.path("versions").get(0).path("id").asLong();
        submitAndApprove(adminToken, versionId);
        MvcResult trialResult = mockMvc.perform(post("/api/m3/trials")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "recipeId", recipeId,
                                "versionId", versionId,
                                "trialDate", "2026-12-29"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long trialId = readBody(trialResult).path("data").path("id").asLong();

        // 6 并发录入结论：仅 1 次成功，其余因结论已录入被拒
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            tasks.add(() -> mockMvc.perform(post("/api/m3/trials/" + trialId + "/conclusion")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "slump", "180mm",
                                    "strength7d", 28.5,
                                    "strength28d", 38.2,
                                    "conclusion", "PASS",
                                    "remark", "并发结论-" + idx
                            ))))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> statuses = runConcurrently(tasks);
        assertThat(statuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 400).count()).isEqualTo(5);
        mockMvc.perform(get("/api/m3/trials").param("recipeId", String.valueOf(recipeId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].conclusion").value("PASS"));
    }

    private List<Integer> runConcurrently(List<Callable<Integer>> tasks) throws Exception {
        int count = tasks.size();
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        try {
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("并发任务等待启动超时");
                    }
                    return task.call();
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(30, TimeUnit.SECONDS));
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void m3NumericPrecisionValidationRejectsExcessDigits() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();

        // 配方明细：理论用量 3 位小数、含水率/损耗率 3 位小数
        mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(recipePayload("REC-NUM-" + suffix, null, "精度校验配方",
                                List.of(item("水泥", "CEMENT", null, 1.2345, 0, 0))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
        mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(recipePayload("REC-NUM-M-" + suffix, null, "精度校验配方",
                                List.of(item("水泥", "CEMENT", null, 300, 1.2345, 0))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
        mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(recipePayload("REC-NUM-L-" + suffix, null, "精度校验配方",
                                List.of(item("水泥", "CEMENT", null, 300, 0, 1.2345))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));

        // 合法 3 位小数可保存；编辑草稿版本/新建版本同样校验精度
        JsonNode created = createRecipe(adminToken, "REC-NUM-OK-" + suffix, null, "C30", "180±20mm", null,
                List.of(item("水泥", "CEMENT", null, 300.123, 1.234, 0.567)), "初始版本");
        long recipeId = created.path("recipe").path("id").asLong();
        long versionId = created.path("versions").get(0).path("id").asLong();
        assertThat(created.path("versions").get(0).path("items").get(0).path("theoreticalDosage").decimalValue())
                .isEqualByComparingTo("300.123");
        mockMvc.perform(put("/api/m3/recipe-versions/" + versionId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("items",
                                List.of(item("水泥", "CEMENT", null, 1.2345, 0, 0))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
        mockMvc.perform(post("/api/m3/recipes/" + recipeId + "/versions")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("items",
                                List.of(item("水泥", "CEMENT", null, 300, 0, 1.2345))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));

        // 材料单价：2 位小数校验（新增/调整）
        mockMvc.perform(post("/api/m3/material-prices")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "materialName", "精度单价材料-" + suffix,
                                "materialType", "CEMENT",
                                "unitPrice", 1.234,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("2 位小数")));
        MvcResult priceResult = mockMvc.perform(post("/api/m3/material-prices")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "materialName", "精度单价材料-" + suffix,
                                "materialType", "CEMENT",
                                "unitPrice", 1.23,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unitPrice").value(1.23))
                .andReturn();
        long priceId = readBody(priceResult).path("data").path("id").asLong();
        mockMvc.perform(put("/api/m3/material-prices/" + priceId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "materialName", "精度单价材料-" + suffix,
                                "materialType", "CEMENT",
                                "unitPrice", 1.234,
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("2 位小数")));
    }

    private Map<String, Object> item(String name, String type, String code, double dosage, double moisture,
                                     double loss) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("materialName", name);
        map.put("materialType", type);
        if (code != null) {
            map.put("materialCode", code);
        }
        map.put("theoreticalDosage", dosage);
        map.put("moistureContent", moisture);
        map.put("lossRate", loss);
        return map;
    }

    private Map<String, Object> recipePayload(String code, Long siteId, String name,
                                              List<Map<String, Object>> items) {
        Map<String, Object> payload = new HashMap<>();
        if (siteId != null) {
            payload.put("siteId", siteId);
        }
        payload.put("code", code);
        payload.put("name", name);
        payload.put("strengthGrade", "C30");
        payload.put("slump", "180±20mm");
        payload.put("status", "ENABLED");
        payload.put("items", items);
        payload.put("changeNote", "初始版本");
        return payload;
    }

    private JsonNode createRecipe(String token, String code, Long siteId, String strengthGrade, String slump,
                                  String impermeability, List<Map<String, Object>> items, String changeNote)
            throws Exception {
        Map<String, Object> payload = new HashMap<>();
        if (siteId != null) {
            payload.put("siteId", siteId);
        }
        payload.put("code", code);
        payload.put("name", code);
        payload.put("strengthGrade", strengthGrade);
        payload.put("slump", slump);
        if (impermeability != null) {
            payload.put("impermeabilityGrade", impermeability);
        }
        payload.put("status", "ENABLED");
        payload.put("items", items);
        payload.put("changeNote", changeNote);
        MvcResult result = mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data");
    }

    private void submitAndApprove(String token, long versionId) throws Exception {
        mockMvc.perform(post("/api/m3/recipe-versions/" + versionId + "/submit")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/m3/recipe-versions/" + versionId + "/approve")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
    }

    private void createPrice(String token, String name, String type, double unitPrice, Long siteId) throws Exception {
        Map<String, Object> payload = new HashMap<>();
        if (siteId != null) {
            payload.put("siteId", siteId);
        }
        payload.put("materialName", name);
        payload.put("materialType", type);
        payload.put("unitPrice", unitPrice);
        payload.put("status", "ENABLED");
        mockMvc.perform(post("/api/m3/material-prices")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk());
    }

    private long createRole(String token, String code, String dataScope, List<Integer> permissionIds) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/system/roles")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", code,
                                "name", code,
                                "dataScope", dataScope,
                                "status", "ENABLED",
                                "permissionIds", new ArrayList<>(permissionIds)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createUser(String token, String username, String password, long orgId, long siteId,
                            List<Long> roleIds) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/system/users")
                        .header("Authorization", bearer(token))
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
