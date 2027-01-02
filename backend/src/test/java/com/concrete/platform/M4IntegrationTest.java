package com.concrete.platform;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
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

class M4IntegrationTest extends AbstractIntegrationTest {

    private static final long SITE_ONE_ID = 2L;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void supplierMaterialPurchaseAppointmentWeighInboundFlow() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-" + suffix, "水泥供应商", null);
        long materialId = createMaterial(adminToken, "水泥-" + suffix, "CEMENT", "吨", 50, null);
        long itemId = createInspectionItem(adminToken, "细度-" + suffix, "CEMENT", "%");

        mockMvc.perform(get("/api/m4/suppliers").param("keyword", "SUP-" + suffix)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/m4/materials").param("keyword", "水泥-" + suffix)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].unit").value("吨"))
                .andExpect(jsonPath("$.data.list[0].safetyStock").value(50.0));
        mockMvc.perform(get("/api/m4/suppliers/options").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id == " + supplierId + ")]").isNotEmpty());
        mockMvc.perform(get("/api/m4/materials/options").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id == " + materialId + ")]").isNotEmpty());

        // 采购下单：草稿→编辑价格→确认下单
        MvcResult poResult = mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialId,
                                "quantity", 100,
                                "unitPrice", 420,
                                "orderDate", "2026-12-24",
                                "expectedDate", "2026-12-26"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.orderNo").isNotEmpty())
                .andReturn();
        long poId = readBody(poResult).path("data").path("id").asLong();
        String poNo = readBody(poResult).path("data").path("orderNo").asText();
        mockMvc.perform(put("/api/m4/purchase-orders/" + poId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialId,
                                "quantity", 100,
                                "unitPrice", 430,
                                "orderDate", "2026-12-24",
                                "expectedDate", "2026-12-26",
                                "remark", "价格调整"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unitPrice").value(430.0));
        mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/confirm")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        // 到货预约
        MvcResult appointmentResult = mockMvc.perform(post("/api/m4/arrival-appointments")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "purchaseOrderId", poId,
                                "appointmentTime", "2026-12-25T02:00:00Z",
                                "vehicleNo", "京A12345",
                                "driverName", "张师傅",
                                "driverPhone", "13800001111"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PLANNED"))
                .andReturn();
        long appointmentId = readBody(appointmentResult).path("data").path("id").asLong();

        // 地磅适配扩展点：MANUAL 可用，DATABASE/API/FILE 预留且提示 Q-06
        mockMvc.perform(get("/api/m4/weighbills/adapters").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].source").value("MANUAL"))
                .andExpect(jsonPath("$.data[0].supported").value(true))
                .andExpect(jsonPath("$.data[1].source").value("DATABASE"))
                .andExpect(jsonPath("$.data[1].supported").value(false));
        mockMvc.perform(post("/api/m4/weighbills/read").param("source", "DATABASE")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("deviceCode", "WB-1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Q-06")));

        // 净重必须等于毛重减皮重
        mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(materialId, supplierId, poId, appointmentId,
                                "京A12345", 50, 10, 39, "2026-12-25T02:10:00Z", "http://photo/1.jpg"))))
                .andExpect(status().isBadRequest());

        // 磅单照片地址协议校验：仅允许 http/https，拒绝 javascript:/ftp:
        mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(materialId, supplierId, poId, appointmentId,
                                "京A12345", 50, 10, 40, "2026-12-25T02:10:00Z", "javascript:alert(1)"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("http/https")));
        mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(materialId, supplierId, poId, appointmentId,
                                "京A12345", 50, 10, 40, "2026-12-25T02:10:00Z", "ftp://photo/1.jpg"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("http/https")));

        // 手工过磅
        MvcResult weighResult = mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(materialId, supplierId, poId, appointmentId,
                                "京A12345", 50, 10, 40, "2026-12-25T02:10:00Z", "http://photo/1.jpg"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WEIGHED"))
                .andExpect(jsonPath("$.data.source").value("MANUAL"))
                .andExpect(jsonPath("$.data.netWeight").value(40.0))
                .andExpect(jsonPath("$.data.photoUrl").value("http://photo/1.jpg"))
                .andReturn();
        long weighId = readBody(weighResult).path("data").path("id").asLong();

        // 过磅后预约与采购订单推进为已到货
        mockMvc.perform(get("/api/m4/arrival-appointments").param("purchaseOrderId", String.valueOf(poId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("ARRIVED"));
        mockMvc.perform(get("/api/m4/purchase-orders").param("keyword", poNo)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("ARRIVED"));

        // 进厂检验 PASS，生成批次并绑定结论
        MvcResult inspectionResult = mockMvc.perform(post("/api/m4/inspections")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "weighRecordId", weighId,
                                "moistureContent", 0.5,
                                "conclusion", "PASS",
                                "remark", "快检合格",
                                "items", List.of(Map.of("itemId", itemId, "resultValue", "7.8", "qualified", true))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conclusion").value("PASS"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andReturn();
        long batchId = readBody(inspectionResult).path("data").path("batchId").asLong();

        // 重复检验被拒绝
        mockMvc.perform(post("/api/m4/inspections")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "weighRecordId", weighId,
                                "conclusion", "PASS",
                                "items", List.of(Map.of("itemId", itemId, "resultValue", "7.8", "qualified", true))
                        ))))
                .andExpect(status().isBadRequest());

        // 入库：批次 IN_STOCK、库存增加、采购订单完成
        mockMvc.perform(post("/api/m4/batches/" + batchId + "/inbound")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_STOCK"))
                .andExpect(jsonPath("$.data.inboundTime").isNotEmpty())
                .andExpect(jsonPath("$.data.stockQuantity").value(40.0))
                .andExpect(jsonPath("$.data.inspectionConclusion").value("PASS"));

        mockMvc.perform(get("/api/m4/inventory/summary").param("keyword", "水泥-" + suffix)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].totalQuantity").value(40.0))
                .andExpect(jsonPath("$.data[0].safetyStock").value(50.0))
                .andExpect(jsonPath("$.data[0].belowSafety").value(true));

        mockMvc.perform(get("/api/m4/inventory/ledger").param("materialId", String.valueOf(materialId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].bizType").value("INBOUND"))
                .andExpect(jsonPath("$.data.list[0].direction").value("IN"))
                .andExpect(jsonPath("$.data.list[0].quantity").value(40.0));

        mockMvc.perform(get("/api/m4/purchase-orders").param("keyword", poNo)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("COMPLETED"));

        // 审计：采购价格编辑、过磅、检验、入库
        assertAuditContains(adminToken, "采购管理", "编辑采购订单", "价格调整");
        assertAuditContains(adminToken, "地磅过磅", "手工过磅", "京A12345");
        assertAuditContains(adminToken, "进厂检验", "进厂检验", "PASS");
        assertAuditContains(adminToken, "入库管理", "批次入库", null);
    }

    @Test
    void inspectionFailureBlocksInboundAndSupportsReturn() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-F-" + suffix, "砂供应商", null);
        long materialId = createMaterial(adminToken, "砂-" + suffix, "SAND", "吨", 10, null);
        long itemId = createInspectionItem(adminToken, "细砂含泥量-" + suffix, "SAND", "%");
        long weighId = createWeigh(adminToken, materialId, supplierId, 30, null, null, "京B00001", null);
        // 检验 PASS 但存在不合格项 → 拒绝
        mockMvc.perform(post("/api/m4/inspections")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "weighRecordId", weighId,
                                "conclusion", "PASS",
                                "items", List.of(Map.of("itemId", itemId, "resultValue", "超标", "qualified", false))
                        ))))
                .andExpect(status().isBadRequest());
        // 检验 FAIL → 批次 REJECTED
        MvcResult failResult = mockMvc.perform(post("/api/m4/inspections")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "weighRecordId", weighId,
                                "conclusion", "FAIL",
                                "remark", "含泥量超标",
                                "items", List.of(Map.of("itemId", itemId, "resultValue", "5.2", "qualified", false))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conclusion").value("FAIL"))
                .andReturn();
        long batchId = readBody(failResult).path("data").path("batchId").asLong();
        String batchNo = readBody(failResult).path("data").path("batchNo").asText();

        // 检验不合格阻止入库
        mockMvc.perform(post("/api/m4/batches/" + batchId + "/inbound")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("检验不合格")));

        // 不合格批次部分退货 10：批次保持 REJECTED，已退数量 10，剩余可退 20
        mockMvc.perform(post("/api/m4/returns")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", batchId, "quantity", 10, "reason", "部分退货"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(10.0))
                .andExpect(jsonPath("$.data.batchNo").isNotEmpty());
        mockMvc.perform(get("/api/m4/batches").param("keyword", batchNo).param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("REJECTED"))
                .andExpect(jsonPath("$.data.list[0].returnedQuantity").value(10.0));

        // 超过剩余可退数量（剩余 20）被拒绝
        mockMvc.perform(post("/api/m4/returns")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", batchId, "quantity", 25, "reason", "超量退货"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("剩余可退数量")));

        // 继续退剩余 20：累计达到净重后批次置为 RETURNED
        mockMvc.perform(post("/api/m4/returns")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", batchId, "quantity", 20, "reason", "退剩余部分"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(20.0));
        mockMvc.perform(get("/api/m4/batches").param("keyword", batchNo).param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("RETURNED"))
                .andExpect(jsonPath("$.data.list[0].returnedQuantity").value(30.0));

        // 已全部退货后不可再入库/退货
        mockMvc.perform(post("/api/m4/batches/" + batchId + "/inbound")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/m4/returns")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", batchId, "reason", "重复退货"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/m4/inventory/summary").param("keyword", "砂-" + suffix)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].totalQuantity").value(0.0));
        assertAuditContains(adminToken, "退货管理", "退货", "部分退货");
    }

    @Test
    void rejectedReturnQuantityPrecisionIsValidatedAndConsistent() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-P-" + suffix, "精度供应商", null);
        long materialId = createMaterial(adminToken, "精度材料-" + suffix, "CEMENT", "吨", 0, null);
        long itemId = createInspectionItem(adminToken, "精度快检-" + suffix, null, null);
        long weighId = createWeigh(adminToken, materialId, supplierId, 10, null, null, "京E00001", null);
        MvcResult failResult = mockMvc.perform(post("/api/m4/inspections")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "weighRecordId", weighId,
                                "conclusion", "FAIL",
                                "items", List.of(Map.of("itemId", itemId, "resultValue", "不合格", "qualified", false))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long batchId = readBody(failResult).path("data").path("batchId").asLong();
        String batchNo = readBody(failResult).path("data").path("batchNo").asText();

        // 超过 NUMERIC(14,3) 精度（4 位小数）被校验拒绝，批次保持原状态且可继续退货
        mockMvc.perform(post("/api/m4/returns")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", batchId, "quantity", new BigDecimal("9.9996"), "reason", "超精度"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
        mockMvc.perform(get("/api/m4/batches").param("keyword", batchNo).param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("REJECTED"))
                .andExpect(jsonPath("$.data.list[0].returnedQuantity").value(0.0));

        // 3 位小数边界：退 9.999 后剩余 0.001，可继续退剩余 0.001 并置为 RETURNED
        mockMvc.perform(post("/api/m4/returns")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", batchId, "quantity", new BigDecimal("9.999"), "reason", "部分退货"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(9.999));
        mockMvc.perform(get("/api/m4/batches").param("keyword", batchNo).param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("REJECTED"))
                .andExpect(jsonPath("$.data.list[0].returnedQuantity").value(9.999));
        mockMvc.perform(post("/api/m4/returns")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", batchId, "quantity", new BigDecimal("0.001"), "reason", "退剩余"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(0.001));
        mockMvc.perform(get("/api/m4/batches").param("keyword", batchNo).param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("RETURNED"))
                .andExpect(jsonPath("$.data.list[0].returnedQuantity").value(10.0));
    }

    @Test
    void taskBindingRequiresEffectiveRecipeVersion() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long lineId = createLine(adminToken, "LINE-M4B-" + suffix);
        long orderId = prepareConfirmedOrder(adminToken, suffix);

        MvcResult recipeResult = mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "REC-M4B-" + suffix,
                                "name", "任务绑定校验配方",
                                "strengthGrade", "C30",
                                "status", "ENABLED",
                                "items", List.of(Map.of(
                                        "materialName", "水泥-" + suffix,
                                        "materialType", "CEMENT",
                                        "theoreticalDosage", 300,
                                        "moistureContent", 0,
                                        "lossRate", 0
                                ))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long recipeId = readBody(recipeResult).path("data").path("recipe").path("id").asLong();
        long versionId = readBody(recipeResult).path("data").path("versions").get(0).path("id").asLong();

        // 草稿版本不可绑定任务单
        mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(taskPayload(orderId, lineId, versionId, "2031-07-04"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("生效")));

        // 待审版本不可绑定
        mockMvc.perform(post("/api/m3/recipe-versions/" + versionId + "/submit")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(taskPayload(orderId, lineId, versionId, "2031-07-04"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("生效")));

        // 生效后可绑定
        mockMvc.perform(post("/api/m3/recipe-versions/" + versionId + "/approve")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        MvcResult taskResult = mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(taskPayload(orderId, lineId, versionId, "2031-07-04"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recipeVersionId").value(versionId))
                .andReturn();
        long taskId = readBody(taskResult).path("data").path("id").asLong();

        // 调整任务单时同样校验：新草稿版本不可绑定
        MvcResult draftVersionResult = mockMvc.perform(post("/api/m3/recipes/" + recipeId + "/versions")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("changeNote", "新草稿版本"))))
                .andExpect(status().isOk())
                .andReturn();
        long draftVersionId = readBody(draftVersionResult).path("data").path("versions").get(0).path("id").asLong();
        Map<String, Object> updatePayload = taskPayload(orderId, lineId, draftVersionId, "2031-07-04");
        updatePayload.remove("orderId");
        updatePayload.put("volume", 10);
        mockMvc.perform(put("/api/m2/tasks/" + taskId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(updatePayload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("生效")));
    }

    @Test
    void concurrentIssuePreventsOverDeduction() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-CI-" + suffix, "并发领用供应商", null);
        long itemId = createInspectionItem(adminToken, "并发领用快检-" + suffix, null, null);
        long materialId = createMaterial(adminToken, "并发领用材料-" + suffix, "CEMENT", "吨", 0, null);
        createInboundBatch(adminToken, materialId, supplierId, 10, itemId);

        // 库存 10，6 个并发请求各领用 6：仅允许 1 个成功，其余库存不足被拒
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> mockMvc.perform(post("/api/m4/inventory/issues")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("materialId", materialId, "quantity", 6, "remark", "并发领用"))))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> statuses = runConcurrently(tasks);
        assertThat(statuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 400).count()).isEqualTo(5);
        assertStock(adminToken, "并发领用材料-" + suffix, 4.0);

        MvcResult ledger = mockMvc.perform(get("/api/m4/inventory/ledger")
                        .param("materialId", String.valueOf(materialId))
                        .param("bizType", "ISSUE")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readBody(ledger).path("data").path("total").asLong()).isEqualTo(1);
        assertThat(readBody(ledger).path("data").path("list").get(0).path("quantity").asDouble()).isEqualTo(6.0);
    }

    @Test
    void concurrentInboundAndBackflushPreventDuplicates() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-CD-" + suffix, "并发入库供应商", null);
        long itemId = createInspectionItem(adminToken, "并发入库快检-" + suffix, null, null);

        // 1）同一批次并发入库 6 次：仅 1 次成功，库存不重复累加
        long inboundMaterial = createMaterial(adminToken, "并发入库材料-" + suffix, "SAND", "吨", 0, null);
        long weighId = createWeigh(adminToken, inboundMaterial, supplierId, 20, null, null, "京D00001", null);
        MvcResult inspection = mockMvc.perform(post("/api/m4/inspections")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "weighRecordId", weighId,
                                "conclusion", "PASS",
                                "items", List.of(Map.of("itemId", itemId, "resultValue", "合格", "qualified", true))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long batchId = readBody(inspection).path("data").path("batchId").asLong();
        List<Callable<Integer>> inboundTasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            inboundTasks.add(() -> mockMvc.perform(post("/api/m4/batches/" + batchId + "/inbound")
                            .header("Authorization", bearer(adminToken)))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> inboundStatuses = runConcurrently(inboundTasks);
        assertThat(inboundStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(inboundStatuses.stream().filter(s -> s == 400).count()).isEqualTo(5);
        assertStock(adminToken, "并发入库材料-" + suffix, 20.0);
        MvcResult inboundLedger = mockMvc.perform(get("/api/m4/inventory/ledger")
                        .param("materialId", String.valueOf(inboundMaterial))
                        .param("bizType", "INBOUND")
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readBody(inboundLedger).path("data").path("total").asLong()).isEqualTo(1);

        // 2）同一任务并发倒冲 6 次：仅 1 次成功，库存只扣减一次
        String bfSuffix = uniqueSuffix();
        long cementId = createMaterial(adminToken, "水泥-" + bfSuffix, "CEMENT", "吨", 0, null);
        long sandId = createMaterial(adminToken, "砂-" + bfSuffix, "SAND", "吨", 0, null);
        long waterId = createMaterial(adminToken, "水-" + bfSuffix, "WATER", "吨", 0, null);
        createInboundBatch(adminToken, cementId, supplierId, 20, itemId);
        createInboundBatch(adminToken, sandId, supplierId, 30, itemId);
        createInboundBatch(adminToken, waterId, supplierId, 10, itemId);
        long versionId = prepareApprovedRecipe(adminToken, bfSuffix);
        long lineId = createLine(adminToken, "LINE-M4C-" + bfSuffix);
        long orderId = prepareConfirmedOrder(adminToken, bfSuffix);
        long taskId = createTask(adminToken, orderId, lineId, versionId, "2031-07-03");

        List<Callable<Integer>> backflushTasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            backflushTasks.add(() -> mockMvc.perform(post("/api/m4/inventory/backflush")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("taskId", taskId, "remark", "并发倒冲"))))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> backflushStatuses = runConcurrently(backflushTasks);
        assertThat(backflushStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(backflushStatuses.stream().filter(s -> s == 400).count()).isEqualTo(5);
        assertStock(adminToken, "水泥-" + bfSuffix, 17.0);
        assertStock(adminToken, "砂-" + bfSuffix, 22.5);
        assertStock(adminToken, "水-" + bfSuffix, 8.4);
        mockMvc.perform(get("/api/m4/inventory/issues").param("taskId", String.valueOf(taskId))
                        .param("size", "100").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3));
    }

    @Test
    void concurrentStocktakeAndIssueStayConsistent() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-CS-" + suffix, "并发盘点供应商", null);
        long itemId = createInspectionItem(adminToken, "并发盘点快检-" + suffix, null, null);
        long materialId = createMaterial(adminToken, "并发盘点材料-" + suffix, "SAND", "吨", 0, null);
        long batchId = createInboundBatch(adminToken, materialId, supplierId, 10, itemId);

        // 盘点（实盘 5）与领用 3 并发：两者串行执行，库存与流水必须对平
        List<Callable<Integer>> tasks = List.of(
                () -> mockMvc.perform(post("/api/m4/stocktakes")
                                .header("Authorization", bearer(adminToken))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of(
                                        "batchId", batchId,
                                        "countedQuantity", 5,
                                        "stocktakeDate", "2026-12-25",
                                        "remark", "并发盘点"))))
                        .andReturn().getResponse().getStatus(),
                () -> mockMvc.perform(post("/api/m4/inventory/issues")
                                .header("Authorization", bearer(adminToken))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of("materialId", materialId, "quantity", 3, "remark", "并发领用"))))
                        .andReturn().getResponse().getStatus()
        );
        List<Integer> statuses = runConcurrently(tasks);
        assertThat(statuses).containsOnly(200);

        MvcResult summary = mockMvc.perform(get("/api/m4/inventory/summary")
                        .param("keyword", "并发盘点材料-" + suffix)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        BigDecimal stock = readBody(summary).path("data").get(0).path("totalQuantity").decimalValue();
        // 两种合法串行顺序：盘点先 → 5-3=2；领用先 → 盘点覆盖为 5
        assertThat(stock).isIn(new BigDecimal("2.0"), new BigDecimal("5.0"));

        MvcResult ledger = mockMvc.perform(get("/api/m4/inventory/ledger")
                        .param("materialId", String.valueOf(materialId))
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        BigDecimal in = BigDecimal.ZERO;
        BigDecimal out = BigDecimal.ZERO;
        for (JsonNode row : readBody(ledger).path("data").path("list")) {
            if ("IN".equals(row.path("direction").asText())) {
                in = in.add(row.path("quantity").decimalValue());
            } else {
                out = out.add(row.path("quantity").decimalValue());
            }
        }
        assertThat(in.subtract(out)).isEqualByComparingTo(stock);

        MvcResult stocktakes = mockMvc.perform(get("/api/m4/stocktakes")
                        .param("batchId", String.valueOf(batchId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode record = readBody(stocktakes).path("data").path("list").get(0);
        // 账面数只能是 10（盘点先）或 7（领用先），差异与最终库存一致
        assertThat(record.path("bookQuantity").decimalValue()).isIn(new BigDecimal("10.0"), new BigDecimal("7.0"));
        assertThat(record.path("bookQuantity").decimalValue()
                .add(record.path("diffQuantity").decimalValue())).isEqualByComparingTo("5.0");
    }

    @Test
    void manualIssueBackflushStocktakeLossReturnAndReconciliation() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-S-" + suffix, "综合供应商", null);
        long cementId = createMaterial(adminToken, "水泥-" + suffix, "CEMENT", "吨", 5, null);
        long sandId = createMaterial(adminToken, "砂-" + suffix, "SAND", "吨", 5, null);
        long waterId = createMaterial(adminToken, "水-" + suffix, "WATER", "吨", 0, null);
        long genericItem = createInspectionItem(adminToken, "外观-" + suffix, null, null);

        long cementBatch = createInboundBatch(adminToken, cementId, supplierId, 20, genericItem);
        long sandBatch = createInboundBatch(adminToken, sandId, supplierId, 30, genericItem);
        createInboundBatch(adminToken, waterId, supplierId, 10, genericItem);

        // 手工领用水泥 2 吨
        mockMvc.perform(post("/api/m4/inventory/issues")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("materialId", cementId, "quantity", 2, "remark", "手工领用"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.issueType").value("MANUAL"))
                .andExpect(jsonPath("$.data.quantity").value(2.0));
        assertStock(adminToken, "水泥-" + suffix, 18.0);

        // 准备 M2 任务绑定 M3 配方版本（C30：水泥300/砂750/水160 kg/m³，任务方量 10m³）
        long recipeVersionId = prepareApprovedRecipe(adminToken, suffix);
        long lineId = createLine(adminToken, "LINE-M4-" + suffix);
        long orderId = prepareConfirmedOrder(adminToken, suffix);
        long taskId = createTask(adminToken, orderId, lineId, recipeVersionId, "2031-07-01");
        long unboundTaskId = createTask(adminToken, orderId, lineId, null, "2031-07-02");

        // 未绑定配方版本：明确提示不执行
        mockMvc.perform(post("/api/m4/inventory/backflush")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("taskId", unboundTaskId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("未绑定配方版本")));

        // 任务倒冲：水泥 3、砂理论 7.5/实际覆盖 8、水 1.6 吨；记录理论/实际差异
        MvcResult backflushResult = mockMvc.perform(post("/api/m4/inventory/backflush")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "taskId", taskId,
                                "overrides", List.of(Map.of("materialName", "砂-" + suffix, "actualQuantity", 8)),
                                "remark", "任务完成倒冲"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.issues.length()").value(3))
                .andExpect(jsonPath("$.data.recipeVersionNo").value(1))
                .andReturn();
        JsonNode issues = readBody(backflushResult).path("data").path("issues");
        Map<String, JsonNode> issueByMaterial = new HashMap<>();
        issues.forEach(i -> issueByMaterial.put(i.path("materialName").asText(), i));
        assertThat(issueByMaterial.get("水泥-" + suffix).path("theoreticalQuantity").asDouble()).isEqualTo(3.0);
        assertThat(issueByMaterial.get("水泥-" + suffix).path("quantity").asDouble()).isEqualTo(3.0);
        assertThat(issueByMaterial.get("砂-" + suffix).path("theoreticalQuantity").asDouble()).isEqualTo(7.5);
        assertThat(issueByMaterial.get("砂-" + suffix).path("quantity").asDouble()).isEqualTo(8.0);
        assertThat(issueByMaterial.get("砂-" + suffix).path("diffQuantity").asDouble()).isEqualTo(0.5);
        assertThat(issueByMaterial.get("水-" + suffix).path("quantity").asDouble()).isEqualTo(1.6);
        assertStock(adminToken, "水泥-" + suffix, 15.0);
        assertStock(adminToken, "砂-" + suffix, 22.0);
        assertStock(adminToken, "水-" + suffix, 8.4);

        // 同一任务不可重复倒冲
        mockMvc.perform(post("/api/m4/inventory/backflush")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("taskId", taskId))))
                .andExpect(status().isBadRequest());

        // 盘点：盘亏 -0.5 → 再盘盈 +0.5
        MvcResult lossTake = mockMvc.perform(post("/api/m4/stocktakes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "batchId", sandBatch,
                                "countedQuantity", 21.5,
                                "stocktakeDate", "2026-12-23",
                                "remark", "月末盘点盘亏"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookQuantity").value(22.0))
                .andExpect(jsonPath("$.data.diffQuantity").value(-0.5))
                .andExpect(jsonPath("$.data.result").value("LOSS"))
                .andReturn();
        assertStock(adminToken, "砂-" + suffix, 21.5);
        mockMvc.perform(post("/api/m4/stocktakes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "batchId", sandBatch,
                                "countedQuantity", 22.0,
                                "stocktakeDate", "2026-12-24",
                                "remark", "复盘盘盈"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.diffQuantity").value(0.5))
                .andExpect(jsonPath("$.data.result").value("GAIN"));
        assertStock(adminToken, "砂-" + suffix, 22.0);

        // 损耗登记 0.2 吨
        mockMvc.perform(post("/api/m4/inventory/loss")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", sandBatch, "quantity", 0.2, "reason", "受潮损耗"))))
                .andExpect(status().isOk());
        assertStock(adminToken, "砂-" + suffix, 21.8);

        // 库存批次退货 1 吨（部分退货，库存扣减）
        mockMvc.perform(post("/api/m4/returns")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", sandBatch, "quantity", 1, "reason", "库存退货"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(1.0));
        assertStock(adminToken, "砂-" + suffix, 20.8);
        mockMvc.perform(post("/api/m4/returns")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", sandBatch, "quantity", 1000, "reason", "超量退货"))))
                .andExpect(status().isBadRequest());

        // 库存对平：砂流水 IN 合计 - OUT 合计 = 当前批次库存 20.8
        MvcResult ledger = mockMvc.perform(get("/api/m4/inventory/ledger")
                        .param("materialId", String.valueOf(sandId))
                        .param("size", "100")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        BigDecimal in = BigDecimal.ZERO;
        BigDecimal out = BigDecimal.ZERO;
        for (JsonNode row : readBody(ledger).path("data").path("list")) {
            if ("IN".equals(row.path("direction").asText())) {
                in = in.add(row.path("quantity").decimalValue());
            } else {
                out = out.add(row.path("quantity").decimalValue());
            }
        }
        assertThat(in.subtract(out)).isEqualByComparingTo("20.8");
        assertThat(readBody(ledger).toString()).contains("BACKFLUSH").contains("STOCKTAKE_LOSS").contains("LOSS").contains("RETURN");

        // 审计
        assertAuditContains(adminToken, "库存管理", "生产领用", null);
        assertAuditContains(adminToken, "库存管理", "任务倒冲", "任务完成倒冲");
        assertAuditContains(adminToken, "库存管理", "损耗登记", "受潮损耗");
        assertAuditContains(adminToken, "库存盘点", "盘点", "月末盘点盘亏");
        assertAuditContains(adminToken, "退货管理", "退货", "库存退货");
        assertThat(cementBatch).isPositive();
        assertThat(lossTake).isNotNull();
    }

    @Test
    void m4SiteIsolationAndPermissions() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        String password = "M4@123456";
        MvcResult orgResult = mockMvc.perform(post("/api/system/orgs")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "parentId", 1,
                                "code", "SITE-M4-" + suffix,
                                "name", "M4 二号站",
                                "orgType", "SITE",
                                "status", "ENABLED"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long siteTwoId = readBody(orgResult).path("data").path("id").asLong();
        long siteTwoSupplier = createSupplier(adminToken, "SUP-S2-" + suffix, "二号站供应商", siteTwoId);
        long siteTwoMaterial = createMaterial(adminToken, "二号站水泥-" + suffix, "CEMENT", "吨", 10, siteTwoId);
        createSupplier(adminToken, "SUP-S1-" + suffix, "一号站供应商", SITE_ONE_ID);
        createMaterial(adminToken, "一号站水泥-" + suffix, "CEMENT", "吨", 10, SITE_ONE_ID);

        long siteRoleId = createRole(adminToken, "M4_SITE_" + suffix, "SITE",
                List.of(410, 411, 412, 413, 414, 420, 421, 422, 423, 424,
                        430, 431, 432, 433, 434, 440, 441, 442, 443, 450, 451, 460, 461));
        createUser(adminToken, "m4site_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of(siteRoleId));
        String siteToken = login("m4site_" + suffix, password);

        mockMvc.perform(get("/api/m4/suppliers").param("size", "100").header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[?(@.code == 'SUP-S2-" + suffix + "')]").isEmpty());
        mockMvc.perform(get("/api/m4/materials").param("size", "100").header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[?(@.materialName == '二号站水泥-" + suffix + "')]").isEmpty());
        mockMvc.perform(get("/api/m4/suppliers/options").header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == 'SUP-S2-" + suffix + "')]").isEmpty());
        mockMvc.perform(get("/api/m4/materials/options").header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.materialName == '二号站水泥-" + suffix + "')]").isEmpty());
        mockMvc.perform(get("/api/m4/inventory/summary").header("Authorization", bearer(siteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.materialName == '二号站水泥-" + suffix + "')]").isEmpty());

        // 越权创建 / 过磅其他站点材料被拒绝
        mockMvc.perform(post("/api/m4/suppliers")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(supplierPayload("SUP-X-" + suffix, "越权供应商", siteTwoId))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/m4/materials")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(materialPayload("越权材料-" + suffix, "CEMENT", "吨", 10, siteTwoId))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(siteTwoMaterial, siteTwoSupplier, null, null,
                                "京X00001", 30, 10, 20, "2026-12-24T02:00:00Z", null))))
                .andExpect(status().isForbidden());

        // 本站创建自动归属本站
        MvcResult ownMaterial = mockMvc.perform(post("/api/m4/materials")
                        .header("Authorization", bearer(siteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(materialPayload("本站材料-" + suffix, "SAND", "吨", 5, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(SITE_ONE_ID))
                .andReturn();
        assertThat(readBody(ownMaterial).path("data").path("id").asLong()).isPositive();

        // 无 M4 权限访问被拒绝
        createUser(adminToken, "m4none_" + suffix, password, SITE_ONE_ID, SITE_ONE_ID, List.of());
        String noPermToken = login("m4none_" + suffix, password);
        mockMvc.perform(get("/api/m4/materials").header("Authorization", bearer(noPermToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));
    }

    @Test
    void expiredBoundVersionAllowsTaskUpdateAndBackflush() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-EXP-" + suffix, "失效版本供应商", null);
        long itemId = createInspectionItem(adminToken, "失效版本快检-" + suffix, null, null);
        long cementId = createMaterial(adminToken, "水泥-" + suffix, "CEMENT", "吨", 0, null);
        long sandId = createMaterial(adminToken, "砂-" + suffix, "SAND", "吨", 0, null);
        long waterId = createMaterial(adminToken, "水-" + suffix, "WATER", "吨", 0, null);
        createInboundBatch(adminToken, cementId, supplierId, 20, itemId);
        createInboundBatch(adminToken, sandId, supplierId, 30, itemId);
        createInboundBatch(adminToken, waterId, supplierId, 10, itemId);
        long versionId = prepareApprovedRecipe(adminToken, suffix);
        long lineId = createLine(adminToken, "LINE-M4E-" + suffix);
        long orderId = prepareConfirmedOrder(adminToken, suffix);
        long taskId = createTask(adminToken, orderId, lineId, versionId, "2031-07-05");

        // 绑定后配方版本失效：版本选项仍返回完整信息（供任务列表显示）
        mockMvc.perform(post("/api/m3/recipe-versions/" + versionId + "/expire")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        MvcResult options = mockMvc.perform(get("/api/m3/recipe-versions/options")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode expiredOption = null;
        for (JsonNode option : readBody(options).path("data")) {
            if (option.path("versionId").asLong() == versionId) {
                expiredOption = option;
            }
        }
        assertThat(expiredOption).isNotNull();
        assertThat(expiredOption.path("status").asText()).isEqualTo("EXPIRED");
        assertThat(expiredOption.path("recipeName").asText()).isNotBlank();
        assertThat(expiredOption.path("recipeCode").asText()).isNotBlank();
        assertThat(expiredOption.path("versionNo").asInt()).isEqualTo(1);

        // 存量绑定版本失效后，任务调整仍可保存（不因版本后续失效而阻断）
        Map<String, Object> updatePayload = taskPayload(orderId, lineId, versionId, "2031-07-05");
        updatePayload.remove("orderId");
        updatePayload.put("volume", 10);
        mockMvc.perform(put("/api/m2/tasks/" + taskId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(updatePayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recipeVersionId").value(versionId));

        // 失效版本仍可按任务方量倒冲扣库存（绑定时有效即可）
        mockMvc.perform(post("/api/m4/inventory/backflush")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("taskId", taskId, "remark", "失效版本倒冲"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.issues.length()").value(3));
        assertStock(adminToken, "水泥-" + suffix, 17.0);
        assertStock(adminToken, "砂-" + suffix, 22.5);
        assertStock(adminToken, "水-" + suffix, 8.4);
    }

    @Test
    void invalidBoundVersionRejectedForUpdateAndBackflush() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long lineId = createLine(adminToken, "LINE-M4I-" + suffix);
        long orderId = prepareConfirmedOrder(adminToken, suffix);
        MvcResult recipeResult = mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "REC-M4I-" + suffix,
                                "name", "异常绑定校验配方",
                                "strengthGrade", "C30",
                                "status", "ENABLED",
                                "items", List.of(Map.of(
                                        "materialName", "水泥-" + suffix,
                                        "materialType", "CEMENT",
                                        "theoreticalDosage", 300,
                                        "moistureContent", 0,
                                        "lossRate", 0
                                ))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long draftVersionId = readBody(recipeResult).path("data").path("versions").get(0).path("id").asLong();
        long legacyTaskId = createTask(adminToken, orderId, lineId, null, "2031-07-06");

        // 存量异常绑定：任务直接绑定草稿版本 → 调整与倒冲均拒绝
        jdbcTemplate.update("update biz_production_task set recipe_version_id = ? where id = ?",
                draftVersionId, legacyTaskId);
        Map<String, Object> updatePayload = taskPayload(orderId, lineId, draftVersionId, "2031-07-06");
        updatePayload.remove("orderId");
        updatePayload.put("volume", 10);
        mockMvc.perform(put("/api/m2/tasks/" + legacyTaskId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(updatePayload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("无效或从未生效")));
        mockMvc.perform(post("/api/m4/inventory/backflush")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("taskId", legacyTaskId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("不执行倒冲")));

        // 伪造版本 ID → 404
        jdbcTemplate.update("update biz_production_task set recipe_version_id = ? where id = ?",
                999999999L, legacyTaskId);
        updatePayload.put("recipeVersionId", 999999999L);
        mockMvc.perform(put("/api/m2/tasks/" + legacyTaskId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(updatePayload)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/m4/inventory/backflush")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("taskId", legacyTaskId))))
                .andExpect(status().isNotFound());

        // 从未生效的 EXPIRED 版本（effective_at 为空）→ 同样拒绝
        jdbcTemplate.update("update biz_mix_recipe_version set status = 'EXPIRED', effective_at = null where id = ?",
                draftVersionId);
        jdbcTemplate.update("update biz_production_task set recipe_version_id = ? where id = ?",
                draftVersionId, legacyTaskId);
        updatePayload.put("recipeVersionId", draftVersionId);
        mockMvc.perform(put("/api/m2/tasks/" + legacyTaskId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(updatePayload)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/m4/inventory/backflush")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("taskId", legacyTaskId))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void numericPrecisionValidationRejectsExcessDigits() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-NUM-" + suffix, "精度校验供应商", null);

        // 安全库存超过 3 位小数
        mockMvc.perform(post("/api/m4/materials")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(materialPayload("精度校验材料-" + suffix, "CEMENT", "吨", 1.2345, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
        long materialId = createMaterial(adminToken, "精度校验材料-" + suffix, "CEMENT", "吨", 0, null);

        // 采购数量 3 位小数、采购单价 2 位小数
        mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialId,
                                "quantity", new BigDecimal("1.2345"),
                                "unitPrice", 400,
                                "orderDate", "2026-12-27"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
        mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialId,
                                "quantity", 1,
                                "unitPrice", new BigDecimal("1.234"),
                                "orderDate", "2026-12-27"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("2 位小数")));

        // 过磅重量超过 3 位小数
        mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(materialId, supplierId, null, null,
                                "京P00001", 10.1234, 1, 9.1234, "2026-12-27T02:00:00Z", null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));

        // 检验含水率、领用/损耗/盘点数量超过 3 位小数
        long itemId = createInspectionItem(adminToken, "精度校验快检-" + suffix, null, null);
        long weighId = createWeigh(adminToken, materialId, supplierId, 10, null, null, "京P00002", null);
        mockMvc.perform(post("/api/m4/inspections")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "weighRecordId", weighId,
                                "moistureContent", new BigDecimal("0.1234"),
                                "conclusion", "PASS",
                                "items", List.of(Map.of("itemId", itemId, "resultValue", "合格", "qualified", true))
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
        long batchId = createInboundBatch(adminToken, materialId, supplierId, 10, itemId);
        mockMvc.perform(post("/api/m4/inventory/issues")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("materialId", materialId, "quantity", new BigDecimal("1.2345")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
        mockMvc.perform(post("/api/m4/inventory/loss")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("batchId", batchId, "quantity", new BigDecimal("1.2345")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
        mockMvc.perform(post("/api/m4/stocktakes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "batchId", batchId,
                                "countedQuantity", new BigDecimal("1.2345"),
                                "stocktakeDate", "2026-12-27"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("3 位小数")));
    }

    @Test
    void legacyUnsafePhotoUrlIsSanitizedAndHttpsAllowed() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-URL-" + suffix, "照片校验供应商", null);
        long materialId = createMaterial(adminToken, "照片校验材料-" + suffix, "CEMENT", "吨", 0, null);

        // https 协议允许入库
        mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(materialId, supplierId, null, null,
                                "京U00001", 20, 10, 10, "2026-12-27T02:00:00Z", "https://example.com/photo.jpg"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.photoUrl").value("https://example.com/photo.jpg"));

        // 模拟存量非法数据：读取时按无照片兜底返回，不影响列表访问
        MvcResult legacyWeigh = mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(materialId, supplierId, null, null,
                                "京U00002", 20, 10, 10, "2026-12-27T02:00:00Z", "http://photo/legacy.jpg"))))
                .andExpect(status().isOk())
                .andReturn();
        long legacyWeighId = readBody(legacyWeigh).path("data").path("id").asLong();
        String billNo = readBody(legacyWeigh).path("data").path("billNo").asText();
        jdbcTemplate.update("update biz_weigh_record set photo_url = ? where id = ?",
                "javascript:alert(1)", legacyWeighId);
        MvcResult listResult = mockMvc.perform(get("/api/m4/weighbills").param("keyword", billNo)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode row = readBody(listResult).path("data").path("list").get(0);
        assertThat(row.path("photoUrl").isMissingNode() || row.path("photoUrl").isNull()).isTrue();
    }

    @Test
    void cancelPurchaseOrderCancelsPlannedAppointments() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-CAN-" + suffix, "取消订单供应商", null);
        long materialId = createMaterial(adminToken, "取消订单材料-" + suffix, "CEMENT", "吨", 0, null);
        MvcResult poResult = mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialId,
                                "quantity", 50,
                                "unitPrice", 420,
                                "orderDate", "2026-12-27"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long poId = readBody(poResult).path("data").path("id").asLong();
        mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/confirm")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        MvcResult appointmentResult = mockMvc.perform(post("/api/m4/arrival-appointments")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "purchaseOrderId", poId,
                                "appointmentTime", "2026-12-28T02:00:00Z",
                                "vehicleNo", "京C00001"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long appointmentId = readBody(appointmentResult).path("data").path("id").asLong();

        mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/cancel")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        mockMvc.perform(get("/api/m4/arrival-appointments").param("purchaseOrderId", String.valueOf(poId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("CANCELLED"));
        // 已随订单取消的预约不可再单独取消或用于过磅
        mockMvc.perform(post("/api/m4/arrival-appointments/" + appointmentId + "/cancel")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(materialId, supplierId, poId, appointmentId,
                                "京C00001", 20, 10, 10, "2026-12-28T02:10:00Z", null))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void materialRenameAndUnitChangeRespectReferences() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-REN-" + suffix, "改名供应商", null);

        // 仅被 M4 单据引用：允许改名（各列表按 materialId 动态取最新名称），禁止改单位
        long m4MaterialId = createMaterial(adminToken, "可改名材料-" + suffix, "CEMENT", "吨", 5, null);
        mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", m4MaterialId,
                                "quantity", 10,
                                "unitPrice", 400,
                                "orderDate", "2026-12-27"
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/m4/materials/" + m4MaterialId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(materialPayload("改名后材料-" + suffix, "CEMENT", "吨", 5, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.materialName").value("改名后材料-" + suffix));
        mockMvc.perform(get("/api/m4/purchase-orders").param("materialId", String.valueOf(m4MaterialId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].materialName").value("改名后材料-" + suffix));
        mockMvc.perform(put("/api/m4/materials/" + m4MaterialId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(materialPayload("改名后材料-" + suffix, "CEMENT", "千克", 5, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("计量单位")));

        // 被 M3 配方引用：改名与改单位均拒绝，避免配方名称/倒冲换算失配
        long m3MaterialId = createMaterial(adminToken, "配方材料-" + suffix, "SAND", "吨", 0, null);
        mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "REC-M4R-" + suffix,
                                "name", "改名引用校验配方",
                                "strengthGrade", "C30",
                                "status", "ENABLED",
                                "items", List.of(Map.of(
                                        "materialName", "配方材料-" + suffix,
                                        "materialType", "SAND",
                                        "theoreticalDosage", 700,
                                        "moistureContent", 0,
                                        "lossRate", 0
                                ))
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/m4/materials/" + m3MaterialId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(materialPayload("配方材料改名-" + suffix, "SAND", "吨", 0, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("不能修改材料名称")));
        mockMvc.perform(put("/api/m4/materials/" + m3MaterialId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(materialPayload("配方材料-" + suffix, "SAND", "千克", 0, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("计量单位")));
    }

    @Test
    void concurrentCancelPurchaseOrderAndAppointmentAreSerialized() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-CC-" + suffix, "并发取消供应商", null);
        long materialId = createMaterial(adminToken, "并发取消材料-" + suffix, "CEMENT", "吨", 0, null);

        // 采购订单确认 + 到货预约，6 并发取消采购单：仅 1 次成功，其余因状态已取消被拒
        MvcResult poResult = mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialId,
                                "quantity", 50,
                                "unitPrice", 420,
                                "orderDate", "2026-12-29"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long poId = readBody(poResult).path("data").path("id").asLong();
        String poNo = readBody(poResult).path("data").path("orderNo").asText();
        mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/confirm")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/m4/arrival-appointments")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "purchaseOrderId", poId,
                                "appointmentTime", "2026-12-30T02:00:00Z",
                                "vehicleNo", "京K00001"
                        ))))
                .andExpect(status().isOk());

        List<Callable<Integer>> cancelPoTasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            cancelPoTasks.add(() -> mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/cancel")
                            .header("Authorization", bearer(adminToken)))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> cancelPoStatuses = runConcurrently(cancelPoTasks);
        assertThat(cancelPoStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(cancelPoStatuses.stream().filter(s -> s == 400).count()).isEqualTo(5);
        mockMvc.perform(get("/api/m4/purchase-orders").param("keyword", poNo)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("CANCELLED"));
        mockMvc.perform(get("/api/m4/arrival-appointments").param("purchaseOrderId", String.valueOf(poId))
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].status").value("CANCELLED"));

        // 到货预约并发取消：仅 1 次成功
        MvcResult po2 = mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialId,
                                "quantity", 30,
                                "unitPrice", 420,
                                "orderDate", "2026-12-29"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long po2Id = readBody(po2).path("data").path("id").asLong();
        mockMvc.perform(post("/api/m4/purchase-orders/" + po2Id + "/confirm")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        MvcResult ap2 = mockMvc.perform(post("/api/m4/arrival-appointments")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "purchaseOrderId", po2Id,
                                "appointmentTime", "2026-12-30T03:00:00Z",
                                "vehicleNo", "京K00002"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long appointmentId = readBody(ap2).path("data").path("id").asLong();
        List<Callable<Integer>> cancelApTasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            cancelApTasks.add(() -> mockMvc.perform(post("/api/m4/arrival-appointments/" + appointmentId + "/cancel")
                            .header("Authorization", bearer(adminToken)))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> cancelApStatuses = runConcurrently(cancelApTasks);
        assertThat(cancelApStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(cancelApStatuses.stream().filter(s -> s == 400).count()).isEqualTo(5);
    }

    @Test
    void materialUpdateAndReferenceCreationAreSerializedByRowLock() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-LK-" + suffix, "锁校验供应商", null);
        long materialId = createMaterial(adminToken, "锁校验材料-" + suffix, "CEMENT", "吨", 5, null);

        // 外部事务持有材料行 FOR UPDATE 锁时，材料改名请求必须阻塞等待锁释放
        int renameStatus = runWhileMaterialRowLocked(materialId, () -> mockMvc.perform(put("/api/m4/materials/" + materialId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(materialPayload("锁校验材料改名-" + suffix, "CEMENT", "吨", 5, null))))
                .andReturn().getResponse().getStatus());
        assertThat(renameStatus).isEqualTo(200);

        // 采购订单创建同样需等待材料行锁释放，避免与改名/改单位校验并发穿透
        int purchaseStatus = runWhileMaterialRowLocked(materialId, () -> mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialId,
                                "quantity", 10,
                                "unitPrice", 420,
                                "orderDate", "2026-12-29"
                        ))))
                .andReturn().getResponse().getStatus());
        assertThat(purchaseStatus).isEqualTo(200);

        // M3 配方创建引用同名材料时也需等待材料行锁释放
        int recipeStatus = runWhileMaterialRowLocked(materialId, () -> mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "REC-LK-" + suffix,
                                "name", "锁校验配方",
                                "strengthGrade", "C30",
                                "status", "ENABLED",
                                "items", List.of(Map.of(
                                        "materialName", "锁校验材料改名-" + suffix,
                                        "materialType", "CEMENT",
                                        "theoreticalDosage", 300,
                                        "moistureContent", 0,
                                        "lossRate", 0
                                ))
                        ))))
                .andReturn().getResponse().getStatus());
        assertThat(recipeStatus).isEqualTo(200);
    }

    @Test
    void concurrentWeighAndCancelPurchaseOrderDoNotDeadlock() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-DL-" + suffix, "死锁校验供应商", null);
        long materialId = createMaterial(adminToken, "死锁校验材料-" + suffix, "CEMENT", "吨", 0, null);

        // 多轮并发：过磅（仅带预约 ID，走 材料->订单->预约 加锁顺序）与取消采购单（订单->预约）同时执行
        for (int round = 0; round < 3; round++) {
            final int roundIdx = round;
            MvcResult poResult = mockMvc.perform(post("/api/m4/purchase-orders")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "supplierId", supplierId,
                                    "materialId", materialId,
                                    "quantity", 50,
                                    "unitPrice", 420,
                                    "orderDate", "2026-12-30"
                            ))))
                    .andExpect(status().isOk())
                    .andReturn();
            long poId = readBody(poResult).path("data").path("id").asLong();
            String poNo = readBody(poResult).path("data").path("orderNo").asText();
            mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/confirm")
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk());
            MvcResult apResult = mockMvc.perform(post("/api/m4/arrival-appointments")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "purchaseOrderId", poId,
                                    "appointmentTime", "2026-12-31T02:00:00Z",
                                    "vehicleNo", "京L" + roundIdx + suffix.substring(Math.max(0, suffix.length() - 4))
                            ))))
                    .andExpect(status().isOk())
                    .andReturn();
            long appointmentId = readBody(apResult).path("data").path("id").asLong();

            List<Callable<Integer>> tasks = List.of(
                    () -> mockMvc.perform(post("/api/m4/weighbills")
                                    .header("Authorization", bearer(adminToken))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(json(weighPayload(materialId, supplierId, null, appointmentId,
                                            "京L" + roundIdx, 20, 10, 10, "2026-12-31T02:10:00Z", null))))
                            .andReturn().getResponse().getStatus(),
                    () -> mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/cancel")
                                    .header("Authorization", bearer(adminToken)))
                            .andReturn().getResponse().getStatus()
            );
            List<Integer> statuses = runConcurrently(tasks);
            // 两种串行结果：过磅成功→采购单 ARRIVED 取消被拒(400)；或取消成功(200)→过磅被拒(400)
            assertThat(statuses).containsOnlyOnce(200);
            assertThat(statuses.stream().filter(s -> s == 400).count()).isEqualTo(1);

            MvcResult poQuery = mockMvc.perform(get("/api/m4/purchase-orders").param("keyword", poNo)
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andReturn();
            String poStatus = readBody(poQuery).path("data").path("list").get(0).path("status").asText();
            MvcResult apQuery = mockMvc.perform(get("/api/m4/arrival-appointments")
                            .param("purchaseOrderId", String.valueOf(poId))
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andReturn();
            String apStatus = readBody(apQuery).path("data").path("list").get(0).path("status").asText();
            if ("ARRIVED".equals(poStatus)) {
                assertThat(apStatus).isEqualTo("ARRIVED");
            } else {
                assertThat(poStatus).isEqualTo("CANCELLED");
                assertThat(apStatus).isEqualTo("CANCELLED");
            }
        }
    }

    @Test
    void createAppointmentLocksMaterialBeforePurchaseOrder() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-AL-" + suffix, "预约锁顺序供应商", null);
        long materialId = createMaterial(adminToken, "预约锁顺序材料-" + suffix, "CEMENT", "吨", 0, null);
        MvcResult poResult = mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialId,
                                "quantity", 50,
                                "unitPrice", 420,
                                "orderDate", "2027-01-01"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long poId = readBody(poResult).path("data").path("id").asLong();
        mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/confirm")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());

        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> holder = pool.submit(() -> {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                jdbcTemplate.queryForObject("select id from biz_material_archive where id = ? for update",
                        Long.class, materialId);
                locked.countDown();
                try {
                    release.await(15, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            });
            return null;
        });
        try {
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
            // 材料行被外部事务持锁时，创建到货预约应先阻塞在材料锁，而不是先持有采购订单锁
            Future<Integer> appointmentFuture = pool.submit(() -> mockMvc.perform(post("/api/m4/arrival-appointments")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "purchaseOrderId", poId,
                                    "appointmentTime", "2027-01-02T02:00:00Z",
                                    "vehicleNo", "京N00001"
                            ))))
                    .andReturn().getResponse().getStatus());
            // 通过 pg_stat_activity 等待数据库实际出现材料行 FOR UPDATE 锁等待，避免固定 sleep 假通过
            assertThat(awaitMaterialLockWait()).as("创建到货预约应在材料行锁上等待").isTrue();
            assertThat(appointmentFuture.isDone()).isFalse();

            // 此时取消采购单（仅锁订单行）应立即成功；若预约创建先锁订单则会阻塞导致超时
            Future<Integer> cancelFuture = pool.submit(() -> mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/cancel")
                            .header("Authorization", bearer(adminToken)))
                    .andReturn().getResponse().getStatus());
            assertThat(cancelFuture.get(5, TimeUnit.SECONDS)).isEqualTo(200);

            release.countDown();
            // 材料锁释放后预约创建获取材料锁 -> 订单锁，看到订单已取消返回 400
            assertThat(appointmentFuture.get(10, TimeUnit.SECONDS)).isEqualTo(400);
            holder.get(10, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void createAppointmentRejectsOrderMaterialChangedWhileWaiting() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-MC-" + suffix, "改材料窗口供应商", null);
        long materialA = createMaterial(adminToken, "窗口材料A-" + suffix, "CEMENT", "吨", 0, null);
        long materialB = createMaterial(adminToken, "窗口材料B-" + suffix, "SAND", "吨", 0, null);
        MvcResult poResult = mockMvc.perform(post("/api/m4/purchase-orders")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "supplierId", supplierId,
                                "materialId", materialA,
                                "quantity", 50,
                                "unitPrice", 420,
                                "orderDate", "2027-01-02"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long poId = readBody(poResult).path("data").path("id").asLong();

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch aLocked = new CountDownLatch(1);
        CountDownLatch releaseA = new CountDownLatch(1);
        CountDownLatch bLocked = new CountDownLatch(1);
        CountDownLatch releaseB = new CountDownLatch(1);
        Future<?> holderA = holdMaterialLock(pool, materialA, aLocked, releaseA);
        try {
            assertThat(aLocked.await(5, TimeUnit.SECONDS)).isTrue();
            // 预约创建先无锁读取订单材料 A，随后阻塞在材料 A 行锁上
            Future<Integer> appointmentFuture = pool.submit(() -> mockMvc.perform(post("/api/m4/arrival-appointments")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "purchaseOrderId", poId,
                                    "appointmentTime", "2027-01-03T02:00:00Z",
                                    "vehicleNo", "京Q00001"
                            ))))
                    .andReturn().getResponse().getStatus());
            assertThat(awaitMaterialLockWait()).as("创建到货预约应在材料 A 行锁上等待").isTrue();

            // 等待期间把草稿订单材料改为 B 并确认
            mockMvc.perform(put("/api/m4/purchase-orders/" + poId)
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "supplierId", supplierId,
                                    "materialId", materialB,
                                    "quantity", 50,
                                    "unitPrice", 420,
                                    "orderDate", "2027-01-02"
                            ))))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/confirm")
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk());

            // 持有材料 B 行锁（模拟另一条「材料 B -> 订单」路径），释放材料 A 后预约应立即因材料不一致被拒，
            // 不得对材料 B 触发隐式外键锁等待，更不得与另一路径构成死锁
            Future<?> holderB = holdMaterialLock(pool, materialB, bLocked, releaseB);
            assertThat(bLocked.await(5, TimeUnit.SECONDS)).isTrue();
            releaseA.countDown();
            assertThat(appointmentFuture.get(5, TimeUnit.SECONDS)).isEqualTo(409);
            releaseB.countDown();
            holderA.get(5, TimeUnit.SECONDS);
            holderB.get(5, TimeUnit.SECONDS);

            mockMvc.perform(get("/api/m4/arrival-appointments").param("purchaseOrderId", String.valueOf(poId))
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(0));
        } finally {
            releaseA.countDown();
            releaseB.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentCreateAppointmentWithWeighAndPurchaseEdit() throws Exception {
        String adminToken = loginAsAdmin();
        String suffix = uniqueSuffix();
        long supplierId = createSupplier(adminToken, "SUP-CA-" + suffix, "预约并发供应商", null);
        long materialId = createMaterial(adminToken, "预约并发材料-" + suffix, "CEMENT", "吨", 0, null);

        for (int round = 0; round < 3; round++) {
            final int roundIdx = round;
            MvcResult poResult = mockMvc.perform(post("/api/m4/purchase-orders")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "supplierId", supplierId,
                                    "materialId", materialId,
                                    "quantity", 50,
                                    "unitPrice", 420,
                                    "orderDate", "2027-01-01"
                            ))))
                    .andExpect(status().isOk())
                    .andReturn();
            long poId = readBody(poResult).path("data").path("id").asLong();
            String poNo = readBody(poResult).path("data").path("orderNo").asText();
            mockMvc.perform(post("/api/m4/purchase-orders/" + poId + "/confirm")
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk());
            MvcResult existingAp = mockMvc.perform(post("/api/m4/arrival-appointments")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "purchaseOrderId", poId,
                                    "appointmentTime", "2027-01-02T02:00:00Z",
                                    "vehicleNo", "京W" + roundIdx
                            ))))
                    .andExpect(status().isOk())
                    .andReturn();
            long existingAppointmentId = readBody(existingAp).path("data").path("id").asLong();
            MvcResult draftPo = mockMvc.perform(post("/api/m4/purchase-orders")
                            .header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "supplierId", supplierId,
                                    "materialId", materialId,
                                    "quantity", 30,
                                    "unitPrice", 410,
                                    "orderDate", "2027-01-01"
                            ))))
                    .andExpect(status().isOk())
                    .andReturn();
            long draftPoId = readBody(draftPo).path("data").path("id").asLong();

            // 并发：创建新到货预约、过磅（使用已有预约）、编辑另一草稿采购单，三者共享同一材料行
            List<Callable<Integer>> tasks = List.of(
                    () -> mockMvc.perform(post("/api/m4/arrival-appointments")
                                    .header("Authorization", bearer(adminToken))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(json(Map.of(
                                            "purchaseOrderId", poId,
                                            "appointmentTime", "2027-01-02T03:00:00Z",
                                            "vehicleNo", "京M" + roundIdx
                                    ))))
                            .andReturn().getResponse().getStatus(),
                    () -> mockMvc.perform(post("/api/m4/weighbills")
                                    .header("Authorization", bearer(adminToken))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(json(weighPayload(materialId, supplierId, poId, existingAppointmentId,
                                            "京W" + roundIdx, 20, 10, 10, "2027-01-02T02:10:00Z", null))))
                            .andReturn().getResponse().getStatus(),
                    () -> mockMvc.perform(put("/api/m4/purchase-orders/" + draftPoId)
                                    .header("Authorization", bearer(adminToken))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(json(Map.of(
                                            "supplierId", supplierId,
                                            "materialId", materialId,
                                            "quantity", 35,
                                            "unitPrice", 415,
                                            "orderDate", "2027-01-01"
                                    ))))
                            .andReturn().getResponse().getStatus()
            );
            List<Integer> statuses = runConcurrently(tasks);
            assertThat(statuses).doesNotContain(500);
            assertThat(statuses.get(0)).isIn(200, 400);
            assertThat(statuses.get(1)).isEqualTo(200);
            assertThat(statuses.get(2)).isEqualTo(200);

            mockMvc.perform(get("/api/m4/purchase-orders").param("keyword", poNo)
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.list[0].status").value("ARRIVED"));
            mockMvc.perform(get("/api/m4/arrival-appointments").param("purchaseOrderId", String.valueOf(poId))
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.list[?(@.id == " + existingAppointmentId + ")].status")
                            .value(org.hamcrest.Matchers.contains("ARRIVED")));
        }
    }

    // ---------- helpers ----------

    /**
     * 轮询 pg_stat_activity，等待某个活动会话在材料档案行 FOR UPDATE 锁上阻塞。
     */
    private boolean awaitMaterialLockWait() throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            Integer waiting = jdbcTemplate.queryForObject(
                    "select count(*) from pg_stat_activity where datname = current_database() "
                            + "and pid <> pg_backend_pid() and state = 'active' and wait_event_type = 'Lock' "
                            + "and query ilike '%biz_material_archive%' "
                            + "and (query ilike '%for no key update%' or query ilike '%for update%')",
                    Integer.class);
            if (waiting != null && waiting > 0) {
                return true;
            }
            Thread.sleep(25);
        }
        return false;
    }

    /**
     * 在独立事务中持有材料行 FOR UPDATE 锁，直到 release 释放。
     */
    private Future<?> holdMaterialLock(ExecutorService pool, long materialId, CountDownLatch locked,
                                       CountDownLatch release) {
        return pool.submit(() -> {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                jdbcTemplate.queryForObject("select id from biz_material_archive where id = ? for update",
                        Long.class, materialId);
                locked.countDown();
                try {
                    release.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            });
            return null;
        });
    }

    /**
     * 在独立事务中持有材料行 FOR UPDATE 锁，验证目标操作会阻塞等待锁释放后再执行。
     */
    private int runWhileMaterialRowLocked(long materialId, Callable<Integer> action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> holder = pool.submit(() -> {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                jdbcTemplate.queryForObject("select id from biz_material_archive where id = ? for update",
                        Long.class, materialId);
                locked.countDown();
                try {
                    release.await(15, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            });
            return null;
        });
        try {
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
            Future<Integer> future = pool.submit(action);
            Thread.sleep(400);
            assertThat(future.isDone()).as("操作应等待材料行锁释放").isFalse();
            release.countDown();
            int status = future.get(15, TimeUnit.SECONDS);
            holder.get(15, TimeUnit.SECONDS);
            return status;
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    /**
     * 使用 CountDownLatch 让多个请求尽量同时发起，返回每个请求的 HTTP 状态码。
     */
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

    private Map<String, Object> supplierPayload(String code, String name, Long siteId) {
        Map<String, Object> payload = new HashMap<>();
        if (siteId != null) {
            payload.put("siteId", siteId);
        }
        payload.put("code", code);
        payload.put("name", name);
        payload.put("contactName", "联系人");
        payload.put("contactPhone", "13800000000");
        payload.put("status", "ENABLED");
        return payload;
    }

    private Map<String, Object> materialPayload(String name, String type, String unit, double safetyStock, Long siteId) {
        Map<String, Object> payload = new HashMap<>();
        if (siteId != null) {
            payload.put("siteId", siteId);
        }
        payload.put("materialName", name);
        payload.put("materialType", type);
        payload.put("unit", unit);
        payload.put("safetyStock", safetyStock);
        payload.put("status", "ENABLED");
        return payload;
    }

    private Map<String, Object> weighPayload(long materialId, long supplierId, Long poId, Long appointmentId,
                                             String vehicleNo, double gross, double tare, double net,
                                             String weighedAt, String photoUrl) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("vehicleNo", vehicleNo);
        payload.put("materialId", materialId);
        payload.put("supplierId", supplierId);
        if (poId != null) payload.put("purchaseOrderId", poId);
        if (appointmentId != null) payload.put("appointmentId", appointmentId);
        payload.put("grossWeight", gross);
        payload.put("tareWeight", tare);
        payload.put("netWeight", net);
        payload.put("weighedAt", weighedAt);
        if (photoUrl != null) payload.put("photoUrl", photoUrl);
        return payload;
    }

    private long createSupplier(String token, String code, String name, Long siteId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m4/suppliers")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(supplierPayload(code, name, siteId))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createMaterial(String token, String name, String type, String unit, double safetyStock, Long siteId)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m4/materials")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(materialPayload(name, type, unit, safetyStock, siteId))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createInspectionItem(String token, String name, String materialType, String unit) throws Exception {
        Map<String, Object> payload = new HashMap<>();
        payload.put("itemName", name);
        payload.put("sortOrder", 1);
        payload.put("status", "ENABLED");
        if (materialType != null) payload.put("materialType", materialType);
        if (unit != null) payload.put("unit", unit);
        MvcResult result = mockMvc.perform(post("/api/m4/inspection-items")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createWeigh(String token, long materialId, long supplierId, double net, Long poId,
                             Long appointmentId, String vehicleNo, String photoUrl) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m4/weighbills")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(weighPayload(materialId, supplierId, poId, appointmentId, vehicleNo,
                                net + 10, 10, net, "2026-12-24T02:00:00Z", photoUrl))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long createInboundBatch(String token, long materialId, long supplierId, double net, long itemId)
            throws Exception {
        long weighId = createWeigh(token, materialId, supplierId, net, null, null, "京C" + uniqueSuffix().substring(0, 5), null);
        MvcResult inspection = mockMvc.perform(post("/api/m4/inspections")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "weighRecordId", weighId,
                                "conclusion", "PASS",
                                "items", List.of(Map.of("itemId", itemId, "resultValue", "合格", "qualified", true))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long batchId = readBody(inspection).path("data").path("batchId").asLong();
        mockMvc.perform(post("/api/m4/batches/" + batchId + "/inbound")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
        return batchId;
    }

    private void assertStock(String token, String materialName, double expected) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/m4/inventory/summary").param("keyword", materialName)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode row = readBody(result).path("data").get(0);
        assertThat(row.path("totalQuantity").asDouble()).isEqualTo(expected);
    }

    private void assertAuditContains(String token, String keyword, String action, String extra) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/system/audit-logs")
                        .param("keyword", keyword)
                        .param("size", "100")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        String body = readBody(result).toString();
        assertThat(body).contains(action);
        if (extra != null) {
            assertThat(body).contains(extra);
        }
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

    private long prepareApprovedRecipe(String token, String suffix) throws Exception {
        Map<String, Object> cement = new LinkedHashMap<>();
        cement.put("materialName", "水泥-" + suffix);
        cement.put("materialType", "CEMENT");
        cement.put("theoreticalDosage", 300);
        cement.put("moistureContent", 0);
        cement.put("lossRate", 0);
        Map<String, Object> sand = new LinkedHashMap<>();
        sand.put("materialName", "砂-" + suffix);
        sand.put("materialType", "SAND");
        sand.put("theoreticalDosage", 750);
        sand.put("moistureContent", 5);
        sand.put("lossRate", 2);
        Map<String, Object> water = new LinkedHashMap<>();
        water.put("materialName", "水-" + suffix);
        water.put("materialType", "WATER");
        water.put("theoreticalDosage", 160);
        water.put("moistureContent", 0);
        water.put("lossRate", 0);
        MvcResult recursive = mockMvc.perform(post("/api/m3/recipes")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "REC-M4-" + suffix,
                                "name", "M4 倒冲配方",
                                "strengthGrade", "C30",
                                "slump", "180±20mm",
                                "status", "ENABLED",
                                "items", List.of(cement, sand, water)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long versionId = readBody(recursive).path("data").path("versions").get(0).path("id").asLong();
        mockMvc.perform(post("/api/m3/recipe-versions/" + versionId + "/submit")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/m3/recipe-versions/" + versionId + "/approve")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
        return versionId;
    }

    private long createLine(String token, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m2/lines")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", code,
                                "name", code,
                                "capacityUnit", "VOLUME",
                                "dailyCapacity", 1000,
                                "truckVolume", 8,
                                "overCapacityPolicy", "WARN",
                                "status", "ENABLED",
                                "slots", List.of()
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }

    private long prepareConfirmedOrder(String token, String suffix) throws Exception {
        MvcResult customer = mockMvc.perform(post("/api/m1/customers")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", "CUS-M4-" + suffix, "name", "M4 客户", "status", "ENABLED"))))
                .andExpect(status().isOk())
                .andReturn();
        long customerId = readBody(customer).path("data").path("id").asLong();
        MvcResult site = mockMvc.perform(post("/api/m1/construction-sites")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("customerId", customerId, "code", "CS-M4-" + suffix,
                                "name", "M4 工地", "status", "ENABLED"))))
                .andExpect(status().isOk())
                .andReturn();
        long constructionSiteId = readBody(site).path("data").path("id").asLong();
        MvcResult contract = mockMvc.perform(post("/api/m1/contracts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "customerId", customerId,
                                "contractNo", "HT-M4-" + suffix,
                                "name", "M4 合同",
                                "totalVolume", 1000,
                                "startDate", "2026-01-01",
                                "endDate", "2035-12-31",
                                "initialPrices", List.of(Map.of("strengthGrade", "C30", "unitPrice", 420))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long contractId = readBody(contract).path("data").path("contract").path("id").asLong();
        mockMvc.perform(post("/api/m1/contracts/" + contractId + "/activate")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
        MvcResult order = mockMvc.perform(post("/api/m1/orders")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "customerId", customerId,
                                "constructionSiteId", constructionSiteId,
                                "contractId", contractId,
                                "strengthGrade", "C30",
                                "volume", 10,
                                "pouringTime", "2031-07-01T02:00:00Z"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long orderId = readBody(order).path("data").path("id").asLong();
        mockMvc.perform(post("/api/m1/orders/" + orderId + "/confirm")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
        return orderId;
    }

    private Map<String, Object> taskPayload(long orderId, long lineId, Long recipeVersionId, String planDate) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("orderId", orderId);
        payload.put("lineId", lineId);
        payload.put("planDate", planDate);
        payload.put("startTime", "08:00");
        payload.put("endTime", "10:00");
        payload.put("priority", 5);
        if (recipeVersionId != null) {
            payload.put("recipeVersionId", recipeVersionId);
        }
        return payload;
    }

    private long createTask(String token, long orderId, long lineId, Long recipeVersionId, String planDate)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/m2/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(taskPayload(orderId, lineId, recipeVersionId, planDate))))
                .andExpect(status().isOk())
                .andReturn();
        return readBody(result).path("data").path("id").asLong();
    }
}
