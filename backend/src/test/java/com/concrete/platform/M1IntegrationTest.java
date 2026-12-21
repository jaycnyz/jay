package com.concrete.platform;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class M1IntegrationTest extends AbstractIntegrationTest {

    private static final long SITE_ONE_ID = 2L;

    @Test
    void customerAndConstructionSiteFlow() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String code = "CUS-" + suffix;
        long customerId = createCustomer(adminToken, code, "测试客户", null);
        long siteId = createConstructionSite(adminToken, customerId, "CS-" + suffix, "测试工地");

        mockMvc.perform(get("/api/m1/customers")
                        .param("keyword", code)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].code").value(code))
                .andExpect(jsonPath("$.data.list[0].siteId").value(SITE_ONE_ID));

        mockMvc.perform(get("/api/m1/construction-sites")
                        .param("customerId", String.valueOf(customerId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].customerName").value("测试客户"))
                .andExpect(jsonPath("$.data.list[0].name").value("测试工地"));

        mockMvc.perform(get("/api/m1/customers/options").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == '" + code + "')]").isNotEmpty());

        mockMvc.perform(put("/api/m1/customers/" + customerId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", code,
                                "name", "测试客户改",
                                "contactName", "李工",
                                "contactPhone", "13900001111",
                                "settlementMethod", "按月对账",
                                "status", "ENABLED",
                                "remark", "更新备注"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("测试客户改"))
                .andExpect(jsonPath("$.data.contactName").value("李工"));

        mockMvc.perform(put("/api/m1/construction-sites/" + siteId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "customerId", customerId,
                                "code", "CS-" + suffix,
                                "name", "测试工地改",
                                "address", "测试路 1 号",
                                "contactName", "王工",
                                "contactPhone", "13800002222",
                                "pouringConditions", "夜间禁止施工，限高 4.5m",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.address").value("测试路 1 号"))
                .andExpect(jsonPath("$.data.pouringConditions").value("夜间禁止施工，限高 4.5m"));

        // 客户编码唯一
        mockMvc.perform(post("/api/m1/customers")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(customerPayload(code, "重复客户", null))))
                .andExpect(status().isConflict());
    }

    @Test
    void contractPriceVersionAndAdjustmentFlow() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long customerId = createCustomer(adminToken, "CUS-C-" + suffix, "合同客户", null);
        long contractId = createContract(adminToken, customerId, "HT-" + suffix, "测试合同");

        mockMvc.perform(get("/api/m1/contracts/" + contractId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contract.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.priceVersions.length()").value(1))
                .andExpect(jsonPath("$.data.priceVersions[0].versionNo").value(1))
                .andExpect(jsonPath("$.data.priceVersions[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.data.priceVersions[0].items.length()").value(2));

        mockMvc.perform(post("/api/m1/contracts/" + contractId + "/activate")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contract.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.priceVersions[0].status").value("EFFECTIVE"));

        String adjustmentNo = "ADJ-" + suffix;
        mockMvc.perform(post("/api/m1/contracts/" + contractId + "/price-adjustments")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "adjustmentNo", adjustmentNo,
                                "effectiveDate", "2026-06-01",
                                "reason", "水泥涨价",
                                "items", List.of(Map.of("strengthGrade", "C30", "unitPrice", 430))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.priceVersions.length()").value(2))
                .andExpect(jsonPath("$.data.priceVersions[0].versionNo").value(2))
                .andExpect(jsonPath("$.data.priceVersions[0].status").value("EFFECTIVE"))
                .andExpect(jsonPath("$.data.priceVersions[0].changeType").value("ADJUSTMENT"))
                .andExpect(jsonPath("$.data.priceVersions[0].effectiveFrom").value("2026-06-01"))
                .andExpect(jsonPath("$.data.priceVersions[0].items.length()").value(2))
                .andExpect(jsonPath("$.data.priceVersions[1].status").value("EXPIRED"))
                .andExpect(jsonPath("$.data.priceVersions[1].effectiveTo").value("2026-05-31"))
                .andExpect(jsonPath("$.data.adjustments.length()").value(1))
                .andExpect(jsonPath("$.data.adjustments[0].adjustmentNo").value(adjustmentNo));

        // 验证新版本合并规则：C30 调为 430，未调整的 C35 沿用 450
        MvcResult detailResult = mockMvc.perform(get("/api/m1/contracts/" + contractId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode items = readBody(detailResult).path("data").path("priceVersions").get(0).path("items");
        Map<String, Double> priceMap = new HashMap<>();
        items.forEach(item -> priceMap.put(item.path("strengthGrade").asText(), item.path("unitPrice").asDouble()));
        assertThat(priceMap.get("C30")).isEqualTo(430.0);
        assertThat(priceMap.get("C35")).isEqualTo(450.0);

        // 调价生效日期必须晚于当前版本生效日期
        mockMvc.perform(post("/api/m1/contracts/" + contractId + "/price-adjustments")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "effectiveDate", "2026-01-01",
                                "reason", "非法日期",
                                "items", List.of(Map.of("strengthGrade", "C30", "unitPrice", 440))
                        ))))
                .andExpect(status().isBadRequest());

        // 调价与合同失效均进入审计
        mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "调价")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").isNumber());
        MvcResult adjustAudit = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "合同与价格")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        String adjustAuditBody = readBody(adjustAudit).toString();
        assertThat(adjustAuditBody).contains("调价");
        assertThat(adjustAuditBody).contains(adjustmentNo);
        assertThat(adjustAuditBody).contains("水泥涨价");

        mockMvc.perform(post("/api/m1/contracts/" + contractId + "/invalidate")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contract.status").value("TERMINATED"))
                .andExpect(jsonPath("$.data.priceVersions[0].status").value("EXPIRED"));

        mockMvc.perform(post("/api/m1/contracts/" + contractId + "/price-adjustments")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "effectiveDate", "2026-07-01",
                                "reason", "失效后调价",
                                "items", List.of(Map.of("strengthGrade", "C30", "unitPrice", 450))
                        ))))
                .andExpect(status().isBadRequest());

        MvcResult invalidateAudit = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "合同失效")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readBody(invalidateAudit).path("data").path("total").asLong()).isGreaterThan(0);
    }

    @Test
    void orderLifecycleAndChangeTraceFlow() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long customerId = createCustomer(adminToken, "CUS-O-" + suffix, "订单客户", null);
        long constructionSiteId = createConstructionSite(adminToken, customerId, "CS-O-" + suffix, "订单工地");
        long contractId = createContract(adminToken, customerId, "HT-O-" + suffix, "订单合同");
        mockMvc.perform(post("/api/m1/contracts/" + contractId + "/activate")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        MvcResult createResult = mockMvc.perform(post("/api/m1/orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(orderPayload(customerId, constructionSiteId, contractId,
                                "C30", 100, "2026-12-25T02:00:00Z", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.orderNo").isNotEmpty())
                .andExpect(jsonPath("$.data.customerName").value("订单客户"))
                .andExpect(jsonPath("$.data.constructionSiteName").value("订单工地"))
                .andReturn();
        long orderId = readBody(createResult).path("data").path("id").asLong();

        mockMvc.perform(post("/api/m1/orders/" + orderId + "/confirm")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        mockMvc.perform(post("/api/m1/orders/" + orderId + "/start")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        // 改量
        mockMvc.perform(post("/api/m1/orders/" + orderId + "/changes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("changeType", "QUANTITY", "volume", 120, "reason", "工地加方"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.volume").value(120.0));

        // 改时间
        mockMvc.perform(post("/api/m1/orders/" + orderId + "/changes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("changeType", "TIME", "pouringTime", "2026-12-26T03:00:00Z",
                                "reason", "工地改时间"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pouringTime").value("2026-12-26T03:00:00Z"));

        // 取消
        mockMvc.perform(post("/api/m1/orders/" + orderId + "/changes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("changeType", "CANCEL", "reason", "工地取消"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        // 已取消订单不允许继续变更
        mockMvc.perform(post("/api/m1/orders/" + orderId + "/changes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("changeType", "QUANTITY", "volume", 130, "reason", "无效变更"))))
                .andExpect(status().isBadRequest());

        // 作废
        mockMvc.perform(post("/api/m1/orders/" + orderId + "/void")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "录入错误作废"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("VOIDED"));

        // 变更留痕：操作人、时间与前后值完整
        MvcResult changesResult = mockMvc.perform(get("/api/m1/orders/" + orderId + "/changes")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode changes = readBody(changesResult).path("data");
        assertThat(changes.size()).isEqualTo(4);
        Map<String, JsonNode> byType = new HashMap<>();
        changes.forEach(c -> byType.put(c.path("changeType").asText(), c));
        assertThat(byType.get("QUANTITY").path("oldValue").asText()).isEqualTo("100");
        assertThat(byType.get("QUANTITY").path("newValue").asText()).isEqualTo("120");
        assertThat(byType.get("QUANTITY").path("operatorName").asText()).isEqualTo("平台管理员");
        assertThat(byType.get("QUANTITY").path("reason").asText()).isEqualTo("工地加方");
        assertThat(byType.get("QUANTITY").path("createdAt").asText()).isNotBlank();
        assertThat(byType.get("TIME").path("oldValue").asText()).startsWith("2026-12-25");
        assertThat(byType.get("TIME").path("newValue").asText()).startsWith("2026-12-26");
        assertThat(byType.get("CANCEL").path("oldValue").asText()).isEqualTo("IN_PROGRESS");
        assertThat(byType.get("CANCEL").path("newValue").asText()).isEqualTo("CANCELLED");
        assertThat(byType.get("VOID").path("oldValue").asText()).isEqualTo("CANCELLED");
        assertThat(byType.get("VOID").path("newValue").asText()).isEqualTo("VOIDED");
        assertThat(byType.get("VOID").path("reason").asText()).isEqualTo("录入错误作废");

        // 作废与变更进入审计日志
        MvcResult auditResult = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "要货订单")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        String auditBody = readBody(auditResult).toString();
        assertThat(auditBody).contains("作废订单");
        assertThat(auditBody).contains("订单变更");
        assertThat(auditBody).contains("录入错误作废");

        // 完整流转订单：确认→开始→完成；已完成不可作废
        MvcResult secondResult = mockMvc.perform(post("/api/m1/orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(orderPayload(customerId, constructionSiteId, contractId,
                                "C35", 60, "2026-12-27T02:00:00Z", "ORD-" + suffix))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderNo").value("ORD-" + suffix))
                .andReturn();
        long secondId = readBody(secondResult).path("data").path("id").asLong();
        mockMvc.perform(post("/api/m1/orders/" + secondId + "/confirm").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/m1/orders/" + secondId + "/start").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/m1/orders/" + secondId + "/complete").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
        mockMvc.perform(post("/api/m1/orders/" + secondId + "/void").header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void orderDashboardSummary() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long customerId = createCustomer(adminToken, "CUS-D-" + suffix, "看板客户", null);
        long constructionSiteId = createConstructionSite(adminToken, customerId, "CS-D-" + suffix, "看板工地");
        long contractId = createContract(adminToken, customerId, "HT-D-" + suffix, "看板合同");
        mockMvc.perform(post("/api/m1/contracts/" + contractId + "/activate")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        long orderOne = createOrder(adminToken, customerId, constructionSiteId, contractId,
                "C30", 100, "2030-01-02T02:00:00Z");
        long orderTwo = createOrder(adminToken, customerId, constructionSiteId, contractId,
                "C35", 50, "2030-01-03T02:00:00Z");
        mockMvc.perform(post("/api/m1/orders/" + orderTwo + "/confirm")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        MvcResult dashboardResult = mockMvc.perform(get("/api/m1/order-dashboard")
                        .param("startTime", "2030-01-01T00:00:00Z")
                        .param("endTime", "2030-01-05T00:00:00Z")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount").value(2))
                .andExpect(jsonPath("$.data.totalVolume").value(150.0))
                .andReturn();
        JsonNode data = readBody(dashboardResult).path("data");
        assertThat(data.path("statusSummary").size()).isEqualTo(2);
        Map<String, JsonNode> statusMap = new HashMap<>();
        data.path("statusSummary").forEach(s -> statusMap.put(s.path("status").asText(), s));
        assertThat(statusMap.get("DRAFT").path("count").asLong()).isEqualTo(1);
        assertThat(statusMap.get("DRAFT").path("totalVolume").asDouble()).isEqualTo(100.0);
        assertThat(statusMap.get("CONFIRMED").path("count").asLong()).isEqualTo(1);
        assertThat(statusMap.get("CONFIRMED").path("totalVolume").asDouble()).isEqualTo(50.0);
        assertThat(data.path("siteSummary").get(0).path("constructionSiteId").asLong()).isEqualTo(constructionSiteId);
        assertThat(data.path("siteSummary").get(0).path("constructionSiteName").asText()).isEqualTo("看板工地");
        assertThat(data.path("siteSummary").get(0).path("count").asLong()).isEqualTo(2);
        assertThat(data.path("dateSummary").size()).isEqualTo(2);
        assertThat(orderOne).isPositive();
    }

    @Test
    void paymentRegistrationFlow() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long customerId = createCustomer(adminToken, "CUS-P-" + suffix, "回款客户", null);
        long contractId = createContract(adminToken, customerId, "HT-P-" + suffix, "回款合同");
        long otherCustomerId = createCustomer(adminToken, "CUS-P2-" + suffix, "其他客户", null);
        long otherContractId = createContract(adminToken, otherCustomerId, "HT-P2-" + suffix, "其他合同");

        mockMvc.perform(post("/api/m1/payments")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "customerId", customerId,
                                "contractId", contractId,
                                "amount", 50000,
                                "paymentDate", "2026-12-20",
                                "paymentMethod", "银行转账",
                                "referenceNo", "PAY-" + suffix,
                                "remark", "首笔回款"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customerName").value("回款客户"))
                .andExpect(jsonPath("$.data.contractNo").value("HT-P-" + suffix))
                .andExpect(jsonPath("$.data.amount").value(50000.0));

        mockMvc.perform(get("/api/m1/payments")
                        .param("customerId", String.valueOf(customerId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].referenceNo").value("PAY-" + suffix));

        // 合同不属于所选客户
        mockMvc.perform(post("/api/m1/payments")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "customerId", customerId,
                                "contractId", otherContractId,
                                "amount", 1000,
                                "paymentDate", "2026-12-20"
                        ))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void m1PermissionAndSiteIsolation() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String password = "M1@123456";

        // 新建站点二，并创建归属站点二的客户与合同
        MvcResult orgResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "SITE-M1-" + suffix,
                                "name", "M1 二号站",
                                "orgType", "SITE",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long siteTwoId = readBody(orgResult).path("data").path("id").asLong();
        long siteOneCustomerId = createCustomer(adminToken, "CUS-S1-" + suffix, "一号站客户", SITE_ONE_ID);
        long siteTwoCustomerId = createCustomer(adminToken, "CUS-S2-" + suffix, "二号站客户", siteTwoId);
        long siteTwoContractId = createContract(adminToken, siteTwoCustomerId, "HT-S2-" + suffix, "二号站合同");

        // 站点范围角色：拥有 M1 全部菜单与操作权限
        long siteRoleId = createRole(adminToken, "M1_SITE_" + suffix, "SITE",
                List.of(110, 111, 112, 113, 114, 120, 121, 122, 123, 124, 130, 131, 132, 133, 140, 141, 150));
        long siteUserId = createUser(adminToken, "m1site_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID,
                List.of(siteRoleId));
        String siteToken = login("m1site_" + suffix, password);

        // 站点用户只能看到本站客户与选项
        mockMvc.perform(get("/api/m1/customers")
                        .param("size", "100")
                        .header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[?(@.code == 'CUS-S2-" + suffix + "')]").isEmpty())
                .andExpect(jsonPath("$.data.list[?(@.code == 'CUS-S1-" + suffix + "')]").isNotEmpty());
        mockMvc.perform(get("/api/m1/customers/options").header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == 'CUS-S2-" + suffix + "')]").isEmpty());

        // 跨站访问客户/合同被拒绝
        mockMvc.perform(get("/api/m1/contracts/" + siteTwoContractId).header("Authorization", bearer(siteToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/m1/contracts")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(contractPayload(siteTwoCustomerId, "HT-X-" + suffix, "越权合同"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/m1/customers")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(customerPayload("CUS-X-" + suffix, "跨站客户", siteTwoId))))
                .andExpect(status().isForbidden());

        // 站点用户创建的数据自动归属本站
        MvcResult ownCustomerResult = mockMvc.perform(post("/api/m1/customers")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(customerPayload("CUS-OWN-" + suffix, "本站客户", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(SITE_ONE_ID))
                .andReturn();
        long ownCustomerId = readBody(ownCustomerResult).path("data").path("id").asLong();
        mockMvc.perform(post("/api/m1/contracts")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(contractPayload(ownCustomerId, "HT-OWN-" + suffix, "本站合同"))))
                .andExpect(status().isOk());

        // 无 M1 权限的账号访问 M1 接口返回 403
        createUser(adminToken, "m1none_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of());
        String noPermToken = login("m1none_" + suffix, password);
        mockMvc.perform(get("/api/m1/customers").header("Authorization", bearer(noPermToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        // SELF 数据范围：仅可见本人创建的数据
        long selfRoleId = createRole(adminToken, "M1_SELF_" + suffix, "SELF", List.of(110, 111, 112));
        createUser(adminToken, "m1selfa_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of(selfRoleId));
        createUser(adminToken, "m1selfb_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of(selfRoleId));
        String selfAToken = login("m1selfa_" + suffix, password);
        String selfBToken = login("m1selfb_" + suffix, password);
        String selfCode = "CUS-SELF-" + suffix;
        mockMvc.perform(post("/api/m1/customers")
                        .header("Authorization", bearer(selfAToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(customerPayload(selfCode, "SELF 客户", null))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/m1/customers/options").header("Authorization", bearer(selfAToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == '" + selfCode + "')]").isNotEmpty());
        mockMvc.perform(get("/api/m1/customers/options").header("Authorization", bearer(selfBToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == '" + selfCode + "')]").isEmpty());
        assertThat(siteOneCustomerId).isPositive();
        assertThat(siteUserId).isPositive();
    }

    private Map<String, Object> customerPayload(String code, String name, Long siteId) {
        Map<String, Object> payload = new HashMap<>();
        if (siteId != null) {
            payload.put("siteId", siteId);
        }
        payload.put("code", code);
        payload.put("name", name);
        payload.put("contactName", "联系人");
        payload.put("contactPhone", "13800000000");
        payload.put("settlementMethod", "按月对账");
        payload.put("status", "ENABLED");
        return payload;
    }

    private Map<String, Object> contractPayload(long customerId, String contractNo, String name) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("customerId", customerId);
        payload.put("contractNo", contractNo);
        payload.put("name", name);
        payload.put("totalVolume", 1000);
        payload.put("settlementMethod", "按月对账");
        payload.put("startDate", "2026-01-01");
        payload.put("endDate", "2026-12-31");
        payload.put("initialPrices", List.of(
                Map.of("strengthGrade", "C30", "unitPrice", 420),
                Map.of("strengthGrade", "C35", "unitPrice", 450)
        ));
        return payload;
    }

    private Map<String, Object> orderPayload(long customerId, long constructionSiteId, long contractId,
                                             String strengthGrade, double volume, String pouringTime,
                                             String orderNo) {
        Map<String, Object> payload = new HashMap<>();
        if (orderNo != null) {
            payload.put("orderNo", orderNo);
        }
        payload.put("customerId", customerId);
        payload.put("constructionSiteId", constructionSiteId);
        payload.put("contractId", contractId);
        payload.put("strengthGrade", strengthGrade);
        payload.put("volume", volume);
        payload.put("pouringTime", pouringTime);
        payload.put("slump", "180±20");
        payload.put("pumpMethod", "汽车泵");
        payload.put("specialRequirements", "抗渗 P6");
        return payload;
    }

    private long createCustomer(String token, String code, String name, Long siteId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m1/customers")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(customerPayload(code, name, siteId))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createConstructionSite(String token, long customerId, String code, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m1/construction-sites")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "customerId", customerId,
                                "code", code,
                                "name", name,
                                "address", "测试地址",
                                "contactName", "现场联系人",
                                "contactPhone", "13700000000",
                                "pouringConditions", "常规浇筑",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createContract(String token, long customerId, String contractNo, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m1/contracts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(contractPayload(customerId, contractNo, name))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("contract").path("id").asLong();
    }

    private long createOrder(String token, long customerId, long constructionSiteId, long contractId,
                             String strengthGrade, double volume, String pouringTime) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m1/orders")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(orderPayload(customerId, constructionSiteId, contractId,
                                strengthGrade, volume, pouringTime, null))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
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
