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

class M2IntegrationTest extends AbstractIntegrationTest {

    private static final long SITE_ONE_ID = 2L;

    @Test
    void productionLineCrudAndCapacityConfig() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String code = "LINE-" + suffix;

        MvcResult createResult = mockMvc.perform(post("/api/m2/lines")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(linePayload(code, "1 号产线", "VOLUME", 200, 10, "BLOCK",
                                List.of(Map.of("startTime", "08:00", "endTime", "18:00", "capacity", 150))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.siteId").value(SITE_ONE_ID))
                .andExpect(jsonPath("$.data.capacityUnit").value("VOLUME"))
                .andExpect(jsonPath("$.data.truckVolume").value(10.0))
                .andExpect(jsonPath("$.data.slots.length()").value(1))
                .andReturn();
        long lineId = readBody(createResult).path("data").path("id").asLong();

        mockMvc.perform(put("/api/m2/lines/" + lineId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(linePayload(code, "1 号产线改", "TRUCK", 40, 8, "WARN",
                                List.of(Map.of("startTime", "08:00", "endTime", "12:00", "capacity", 20),
                                        Map.of("startTime", "13:00", "endTime", "18:00", "capacity", 20))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("1 号产线改"))
                .andExpect(jsonPath("$.data.capacityUnit").value("TRUCK"))
                .andExpect(jsonPath("$.data.overCapacityPolicy").value("WARN"))
                .andExpect(jsonPath("$.data.slots.length()").value(2));

        // 编码唯一
        mockMvc.perform(post("/api/m2/lines")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(linePayload(code, "重复产线", "VOLUME", 100, 8, "BLOCK", List.of()))))
                .andExpect(status().isConflict());

        // 时段重叠校验
        mockMvc.perform(post("/api/m2/lines")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(linePayload("LINE-OV-" + suffix, "重叠时段产线", "VOLUME", 100, 8, "BLOCK",
                                List.of(Map.of("startTime", "08:00", "endTime", "12:00", "capacity", 50),
                                        Map.of("startTime", "11:00", "endTime", "15:00", "capacity", 50))))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/m2/lines")
                        .param("keyword", code)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/m2/lines/options").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == '" + code + "')]").isNotEmpty());
    }

    @Test
    void updatingLineWithRetainedSlotsDoesNotConflict() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String code = "LINE-SYNC-" + suffix;
        Map<String, Object> payload = linePayload(code, "时段同步产线", "VOLUME", 300, 8, "WARN",
                List.of(Map.of("startTime", "08:00", "endTime", "12:00", "capacity", 100),
                        Map.of("startTime", "13:00", "endTime", "18:00", "capacity", 120)));
        MvcResult createResult = mockMvc.perform(post("/api/m2/lines")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andReturn();
        long lineId = readBody(createResult).path("data").path("id").asLong();
        long firstSlotId = readBody(createResult).path("data").path("slots").get(0).path("id").asLong();

        // 保留原时间段仅修改产能/名称：应原地更新，不触发唯一约束冲突
        mockMvc.perform(put("/api/m2/lines/" + lineId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(linePayload(code, "时段同步产线改", "VOLUME", 320, 8, "WARN",
                                List.of(Map.of("startTime", "08:00", "endTime", "12:00", "capacity", 110),
                                        Map.of("startTime", "13:00", "endTime", "18:00", "capacity", 130))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.slots.length()").value(2))
                .andExpect(jsonPath("$.data.slots[0].id").value(firstSlotId))
                .andExpect(jsonPath("$.data.slots[0].capacity").value(110.0))
                .andExpect(jsonPath("$.data.slots[1].capacity").value(130.0));

        // 保留一个、删除一个、新增一个时间段
        mockMvc.perform(put("/api/m2/lines/" + lineId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(linePayload(code, "时段同步产线改", "VOLUME", 320, 8, "WARN",
                                List.of(Map.of("startTime", "08:00", "endTime", "12:00", "capacity", 115),
                                        Map.of("startTime", "12:00", "endTime", "18:00", "capacity", 150))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.slots.length()").value(2))
                .andExpect(jsonPath("$.data.slots[0].id").value(firstSlotId))
                .andExpect(jsonPath("$.data.slots[0].capacity").value(115.0))
                .andExpect(jsonPath("$.data.slots[1].startTime").value("12:00"))
                .andExpect(jsonPath("$.data.slots[1].capacity").value(150.0));
    }

    @Test
    void scheduleDraftCapacityCheckAndTruckSplit() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long customerId = createCustomer(adminToken, "CUS-M2-" + suffix, "排产客户");
        long constructionSiteId = createConstructionSite(adminToken, customerId, "CS-M2-" + suffix, "排产工地");
        long contractId = createContract(adminToken, customerId, "HT-M2-" + suffix);
        activateContract(adminToken, contractId);

        long orderA = createConfirmedOrder(adminToken, customerId, constructionSiteId, contractId,
                "C30", 30, "2031-03-01T02:00:00Z");
        long orderB = createConfirmedOrder(adminToken, customerId, constructionSiteId, contractId,
                "C35", 60, "2031-03-01T03:00:00Z");

        // BLOCK 策略：时段产能 80，草稿合计 90 车次负荷? 此处 VOLUME：90 > 80，应阻止
        long blockLineId = createLine(adminToken, "L-BLK-" + suffix, "VOLUME", 100, 8, "BLOCK",
                List.of(Map.of("startTime", "08:00", "endTime", "18:00", "capacity", 80)));
        mockMvc.perform(post("/api/m2/schedule/drafts")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderIds", List.of(orderA, orderB),
                                "lineId", blockLineId,
                                "planDate", "2031-03-01",
                                "startTime", "08:00",
                                "durationMinutes", 60,
                                "priority", 3
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("产线产能超限")));

        // WARN 策略且日产能 80：允许生成草稿并返回超产能提示；验证顺序排布与车次拆分（向上取整）
        long warnLineId = createLine(adminToken, "L-WARN-" + suffix, "VOLUME", 80, 8, "WARN",
                List.of(Map.of("startTime", "08:00", "endTime", "18:00", "capacity", 200)));
        MvcResult draftResult = mockMvc.perform(post("/api/m2/schedule/drafts")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderIds", List.of(orderA, orderB),
                                "lineId", warnLineId,
                                "planDate", "2031-03-01",
                                "startTime", "08:00",
                                "durationMinutes", 60,
                                "priority", 3
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tasks.length()").value(2))
                .andExpect(jsonPath("$.data.warnings.length()").isNotEmpty())
                .andReturn();
        JsonNode tasks = readBody(draftResult).path("data").path("tasks");
        assertThat(tasks.get(0).path("status").asText()).isEqualTo("DRAFT");
        assertThat(tasks.get(0).path("priority").asInt()).isEqualTo(3);
        assertThat(tasks.get(0).path("isInserted").asBoolean()).isFalse();
        assertThat(tasks.get(0).path("truckCount").asInt()).isEqualTo(4);
        assertThat(tasks.get(0).path("plannedStart").asText()).isEqualTo("2031-03-01T00:00:00Z");
        assertThat(tasks.get(0).path("plannedEnd").asText()).isEqualTo("2031-03-01T01:00:00Z");
        assertThat(tasks.get(1).path("truckCount").asInt()).isEqualTo(8);
        assertThat(tasks.get(1).path("plannedStart").asText()).isEqualTo("2031-03-01T01:00:00Z");

        // 同一订单重复生成草稿被拒绝
        mockMvc.perform(post("/api/m2/schedule/drafts")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderIds", List.of(orderA),
                                "lineId", warnLineId,
                                "planDate", "2031-03-01",
                                "startTime", "15:00",
                                "durationMinutes", 60
                        ))))
                .andExpect(status().isBadRequest());

        // 插单：高优先级、标记 isInserted、可覆盖单车方量
        long orderC = createConfirmedOrder(adminToken, customerId, constructionSiteId, contractId,
                "C40", 20, "2031-03-01T06:00:00Z");
        mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderId", orderC,
                                "lineId", warnLineId,
                                "planDate", "2031-03-01",
                                "startTime", "10:00",
                                "endTime", "11:00",
                                "priority", 1,
                                "isInserted", true,
                                "truckVolume", 6
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isInserted").value(true))
                .andExpect(jsonPath("$.data.priority").value(1))
                .andExpect(jsonPath("$.data.truckCount").value(4))
                .andExpect(jsonPath("$.data.capacityWarnings.length()").isNotEmpty());

        // BLOCK 策略下继续插单超产能被拒绝
        long orderD = createConfirmedOrder(adminToken, customerId, constructionSiteId, contractId,
                "C30", 100, "2031-03-01T07:00:00Z");
        mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderId", orderD,
                                "lineId", blockLineId,
                                "planDate", "2031-03-01",
                                "startTime", "08:00",
                                "endTime", "10:00",
                                "volume", 120
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("产线产能超限")));
    }

    @Test
    void taskLifecycleAdjustAndAudit() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long customerId = createCustomer(adminToken, "CUS-M2L-" + suffix, "任务客户");
        long constructionSiteId = createConstructionSite(adminToken, customerId, "CS-M2L-" + suffix, "任务工地");
        long contractId = createContract(adminToken, customerId, "HT-M2L-" + suffix);
        activateContract(adminToken, contractId);
        long orderId = createConfirmedOrder(adminToken, customerId, constructionSiteId, contractId,
                "C30", 25, "2031-03-05T02:00:00Z");
        long lineId = createLine(adminToken, "L-LIFE-" + suffix, "VOLUME", 1000, 8, "WARN", List.of());

        MvcResult createResult = mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderId", orderId,
                                "lineId", lineId,
                                "planDate", "2031-03-05",
                                "startTime", "08:00",
                                "endTime", "09:00",
                                "recipeVersionPlaceholder", "RECIPE-PLACEHOLDER"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.truckCount").value(4))
                .andExpect(jsonPath("$.data.recipeVersionPlaceholder").value("RECIPE-PLACEHOLDER"))
                .andReturn();
        long taskId = readBody(createResult).path("data").path("id").asLong();

        // 排产调整：改时间/方量/单车方量，车次重新计算
        mockMvc.perform(put("/api/m2/tasks/" + taskId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "lineId", lineId,
                                "planDate", "2031-03-05",
                                "startTime", "09:00",
                                "endTime", "10:30",
                                "volume", 25,
                                "truckVolume", 8,
                                "priority", 2,
                                "remark", "调整到 9 点"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.truckCount").value(4))
                .andExpect(jsonPath("$.data.priority").value(2));

        // 状态流转：草稿→已下发→生产中→已完成
        mockMvc.perform(post("/api/m2/tasks/" + taskId + "/dispatch").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISPATCHED"));
        mockMvc.perform(post("/api/m2/tasks/" + taskId + "/start").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PRODUCTION"));
        // 生产中不允许排产调整
        mockMvc.perform(put("/api/m2/tasks/" + taskId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "lineId", lineId,
                                "planDate", "2031-03-05",
                                "startTime", "09:00",
                                "endTime", "10:00",
                                "volume", 25
                        ))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/m2/tasks/" + taskId + "/complete").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
        mockMvc.perform(post("/api/m2/tasks/" + taskId + "/cancel").header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest());

        // 取消任务单（草稿）
        long order2 = createConfirmedOrder(adminToken, customerId, constructionSiteId, contractId,
                "C35", 16, "2031-03-06T02:00:00Z");
        MvcResult secondResult = mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderId", order2,
                                "lineId", lineId,
                                "planDate", "2031-03-06",
                                "startTime", "08:00",
                                "endTime", "09:00"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long secondTaskId = readBody(secondResult).path("data").path("id").asLong();
        mockMvc.perform(post("/api/m2/tasks/" + secondTaskId + "/cancel")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "工地临时停工"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.remark").value(org.hamcrest.Matchers.containsString("工地临时停工")));

        // 审计：排产调整、状态变更、取消
        MvcResult auditResult = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "生产任务")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        String auditBody = readBody(auditResult).toString();
        assertThat(auditBody).contains("下发任务单");
        assertThat(auditBody).contains("开始生产");
        assertThat(auditBody).contains("完成任务单");
        assertThat(auditBody).contains("取消任务单");
        MvcResult adjustAudit = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "排产调整")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readBody(adjustAudit).path("data").path("total").asLong()).isGreaterThan(0);
    }

    @Test
    void constructionSiteTimeConflicts() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long customerId = createCustomer(adminToken, "CUS-CF-" + suffix, "冲突客户");
        long constructionSiteId = createConstructionSite(adminToken, customerId, "CS-CF-" + suffix, "冲突工地");
        long contractId = createContract(adminToken, customerId, "HT-CF-" + suffix);
        activateContract(adminToken, contractId);
        long order1 = createConfirmedOrder(adminToken, customerId, constructionSiteId, contractId,
                "C30", 20, "2031-04-01T02:00:00Z");
        long order2 = createConfirmedOrder(adminToken, customerId, constructionSiteId, contractId,
                "C35", 20, "2031-04-01T05:00:00Z");
        long lineId = createLine(adminToken, "L-CF-" + suffix, "VOLUME", 1000, 8, "WARN", List.of());

        // 任务 1：08:00-09:00（未覆盖订单 1 的 10:00 浇筑时间）
        mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderId", order1,
                                "lineId", lineId,
                                "planDate", "2031-04-01",
                                "startTime", "08:00",
                                "endTime", "09:00"
                        ))))
                .andExpect(status().isOk());
        // 任务 2：08:30-10:30（与任务 1 同一工地时段重叠，且未覆盖订单 2 的 13:00 浇筑时间）
        mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderId", order2,
                                "lineId", lineId,
                                "planDate", "2031-04-01",
                                "startTime", "08:30",
                                "endTime", "10:30"
                        ))))
                .andExpect(status().isOk());

        MvcResult conflictResult = mockMvc.perform(get("/api/m2/schedule/conflicts")
                        .param("startDate", "2031-04-01")
                        .param("endDate", "2031-04-01")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode conflicts = readBody(conflictResult).path("data");
        List<String> types = new ArrayList<>();
        conflicts.forEach(c -> types.add(c.path("type").asText()));
        assertThat(types).contains("ORDER_TIME");
        assertThat(types).contains("SITE_OVERLAP");
        assertThat(conflicts.toString()).contains("未覆盖订单要求浇筑时间");
        assertThat(conflicts.toString()).contains("同一工地排产时段重叠");
    }

    @Test
    void handoverRecordAndAudit() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long lineId = createLine(adminToken, "L-HO-" + suffix, "VOLUME", 500, 8, "BLOCK", List.of());

        mockMvc.perform(post("/api/m2/shift-handovers")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "lineId", lineId,
                                "shiftDate", "2031-05-01",
                                "shiftName", "白班",
                                "outputVolume", 120.5,
                                "outputTrucks", 15,
                                "unfinishedSummary", "剩余 C30 未完成 1 车",
                                "remark", "设备运行正常"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lineName").value("L-HO-" + suffix))
                .andExpect(jsonPath("$.data.handoverUserName").value("平台管理员"))
                .andExpect(jsonPath("$.data.outputVolume").value(120.5))
                .andExpect(jsonPath("$.data.outputTrucks").value(15));

        mockMvc.perform(get("/api/m2/shift-handovers")
                        .param("lineId", String.valueOf(lineId))
                        .param("startDate", "2031-05-01")
                        .param("endDate", "2031-05-01")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].shiftName").value("白班"));

        MvcResult auditResult = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", "交接班")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        String auditBody = readBody(auditResult).toString();
        assertThat(auditBody).contains("提交交接班");
        assertThat(auditBody).contains("剩余 C30 未完成 1 车");
    }

    @Test
    void m2SiteIsolationAndPermissions() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String password = "M2@123456";

        MvcResult orgResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "SITE-M2-" + suffix,
                                "name", "M2 二号站",
                                "orgType", "SITE",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long siteTwoId = readBody(orgResult).path("data").path("id").asLong();
        long siteOneLineId = createLine(adminToken, "L-S1-" + suffix, "VOLUME", 300, 8, "BLOCK", List.of());
        long siteTwoLineId = createLineWithSite(adminToken, siteTwoId, "L-S2-" + suffix, "VOLUME", 300, 8, "BLOCK");

        long customer1 = createCustomer(adminToken, "CUS-M2S1-" + suffix, "M2 一号客户");
        long customer2 = createCustomerInSite(adminToken, "CUS-M2S2-" + suffix, "M2 二号客户", siteTwoId);
        long constructionSite2 = createConstructionSite(adminToken, customer2, "CS-M2S2-" + suffix, "M2 二号工地");
        long contract2 = createContract(adminToken, customer2, "HT-M2S2-" + suffix);
        activateContract(adminToken, contract2);
        long order2 = createConfirmedOrder(adminToken, customer2, constructionSite2, contract2,
                "C30", 30, "2031-06-01T02:00:00Z");

        long siteRoleId = createRole(adminToken, "M2_SITE_" + suffix, "SITE",
                List.of(210, 211, 212, 220, 221, 222, 230, 231, 232, 233, 240, 241));
        createUser(adminToken, "m2site_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of(siteRoleId));
        String siteToken = login("m2site_" + suffix, password);

        mockMvc.perform(get("/api/m2/lines")
                        .param("size", "100")
                        .header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[?(@.code == 'L-S2-" + suffix + "')]").isEmpty())
                .andExpect(jsonPath("$.data.list[?(@.code == 'L-S1-" + suffix + "')]").isNotEmpty());
        mockMvc.perform(get("/api/m2/lines/options").header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == 'L-S2-" + suffix + "')]").isEmpty());
        mockMvc.perform(get("/api/m2/schedule/capacity")
                        .param("lineId", String.valueOf(siteTwoLineId))
                        .header("Authorization", bearer(siteToken)))
                .andExpect(status().isForbidden());
        // 跨站订单排产被拒绝
        mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "orderId", order2,
                                "lineId", siteOneLineId,
                                "planDate", "2031-06-01",
                                "startTime", "08:00",
                                "endTime", "09:00"
                        ))))
                .andExpect(status().isForbidden());
        // 站点用户创建产线自动归属本站；指定其他站点被拒绝
        mockMvc.perform(post("/api/m2/lines")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(linePayload("L-OWN-" + suffix, "本站产线", "VOLUME", 200, 8, "BLOCK", List.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(SITE_ONE_ID));
        mockMvc.perform(post("/api/m2/lines")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(linePayloadWithSite(siteTwoId, "L-X-" + suffix, "越权产线", "VOLUME", 200, 8, "BLOCK"))))
                .andExpect(status().isForbidden());
        // 跨站交接班被拒绝
        mockMvc.perform(post("/api/m2/shift-handovers")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "lineId", siteTwoLineId,
                                "shiftDate", "2031-06-01",
                                "shiftName", "白班"
                        ))))
                .andExpect(status().isForbidden());

        // 无 M2 权限账号访问被拒绝
        createUser(adminToken, "m2none_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of());
        String noPermToken = login("m2none_" + suffix, password);
        mockMvc.perform(get("/api/m2/lines").header("Authorization", bearer(noPermToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));
        assertThat(customer1).isPositive();
    }

    private Map<String, Object> linePayload(String code, String name, String unit, double dailyCapacity,
                                            double truckVolume, String policy, List<Map<String, Object>> slots) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("code", code);
        payload.put("name", name);
        payload.put("lineType", "STIRRING_LINE");
        payload.put("capacityUnit", unit);
        payload.put("dailyCapacity", dailyCapacity);
        payload.put("truckVolume", truckVolume);
        payload.put("overCapacityPolicy", policy);
        payload.put("status", "ENABLED");
        payload.put("slots", slots);
        return payload;
    }

    private Map<String, Object> linePayloadWithSite(long siteId, String code, String name, String unit,
                                                    double dailyCapacity, double truckVolume, String policy) {
        Map<String, Object> payload = linePayload(code, name, unit, dailyCapacity, truckVolume, policy, List.of());
        payload.put("siteId", siteId);
        return payload;
    }

    private long createLine(String token, String code, String unit, double dailyCapacity, double truckVolume,
                            String policy, List<Map<String, Object>> slots) throws Exception {
        return createLineWithSite(token, null, code, unit, dailyCapacity, truckVolume, policy, slots);
    }

    private long createLineWithSite(String token, Long siteId, String code, String unit, double dailyCapacity,
                                    double truckVolume, String policy) throws Exception {
        return createLineWithSite(token, siteId, code, unit, dailyCapacity, truckVolume, policy, List.of());
    }

    private long createLineWithSite(String token, Long siteId, String code, String unit, double dailyCapacity,
                                    double truckVolume, String policy, List<Map<String, Object>> slots) throws Exception {
        Map<String, Object> payload = linePayload(code, code, unit, dailyCapacity, truckVolume, policy, slots);
        if (siteId != null) {
            payload.put("siteId", siteId);
        }
        MvcResult result = mockMvc.perform(post("/api/m2/lines")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createCustomer(String token, String code, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m1/customers")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", name, "status", "ENABLED"))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createCustomerInSite(String token, String code, String name, long siteId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m1/customers")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("siteId", siteId, "code", code, "name", name, "status", "ENABLED"))))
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
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createContract(String token, long customerId, String contractNo) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m1/contracts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "customerId", customerId,
                                "contractNo", contractNo,
                                "name", contractNo,
                                "totalVolume", 1000,
                                "settlementMethod", "按月对账",
                                "startDate", "2026-01-01",
                                "endDate", "2035-12-31",
                                "initialPrices", List.of(Map.of("strengthGrade", "C30", "unitPrice", 420))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("contract").path("id").asLong();
    }

    private void activateContract(String token, long contractId) throws Exception {
        mockMvc.perform(post("/api/m1/contracts/" + contractId + "/activate")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
    }

    private long createConfirmedOrder(String token, long customerId, long constructionSiteId, long contractId,
                                      String strengthGrade, double volume, String pouringTime) throws Exception {
        MvcResult createResult = mockMvc.perform(post("/api/m1/orders")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "customerId", customerId,
                                "constructionSiteId", constructionSiteId,
                                "contractId", contractId,
                                "strengthGrade", strengthGrade,
                                "volume", volume,
                                "pouringTime", pouringTime,
                                "slump", "180±20",
                                "pumpMethod", "汽车泵"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long orderId = readBody(createResult).path("data").path("id").asLong();
        mockMvc.perform(post("/api/m1/orders/" + orderId + "/confirm")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
        return orderId;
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
