package com.concrete.platform.modules.m4.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m4.dto.PurchaseDtos.AppointmentCreateRequest;
import com.concrete.platform.modules.m4.dto.PurchaseDtos.AppointmentVo;
import com.concrete.platform.modules.m4.dto.PurchaseDtos.PurchaseSaveRequest;
import com.concrete.platform.modules.m4.dto.PurchaseDtos.PurchaseVo;
import com.concrete.platform.modules.m4.entity.ArrivalAppointment;
import com.concrete.platform.modules.m4.entity.MaterialArchive;
import com.concrete.platform.modules.m4.entity.PurchaseOrder;
import com.concrete.platform.modules.m4.entity.Supplier;
import com.concrete.platform.modules.m4.repository.ArrivalAppointmentRepository;
import com.concrete.platform.modules.m4.repository.MaterialArchiveRepository;
import com.concrete.platform.modules.m4.repository.PurchaseOrderRepository;
import com.concrete.platform.modules.m4.repository.SupplierRepository;
import com.concrete.platform.modules.system.SystemConstants;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PurchaseService {

    private final PurchaseOrderRepository orderRepository;
    private final ArrivalAppointmentRepository appointmentRepository;
    private final ArchiveService archiveService;
    private final SupplierRepository supplierRepository;
    private final MaterialArchiveRepository materialRepository;
    private final M4ScopeService scopeService;

    public PurchaseService(PurchaseOrderRepository orderRepository,
                           ArrivalAppointmentRepository appointmentRepository,
                           ArchiveService archiveService,
                           SupplierRepository supplierRepository,
                           MaterialArchiveRepository materialRepository,
                           M4ScopeService scopeService) {
        this.orderRepository = orderRepository;
        this.appointmentRepository = appointmentRepository;
        this.archiveService = archiveService;
        this.supplierRepository = supplierRepository;
        this.materialRepository = materialRepository;
        this.scopeService = scopeService;
    }

    public PageResult<PurchaseVo> page(int page, int size, String keyword, String status, Long supplierId,
                                       Long materialId) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<PurchaseOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (!current.isAllScope()) {
                predicates.add(current.getSiteId() == null ? cb.disjunction()
                        : cb.equal(root.get("siteId"), current.getSiteId()));
            }
            if (StringUtils.hasText(keyword)) {
                predicates.add(cb.like(cb.lower(root.get("orderNo")), "%" + keyword.trim().toLowerCase() + "%"));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            if (supplierId != null) {
                predicates.add(cb.equal(root.get("supplierId"), supplierId));
            }
            if (materialId != null) {
                predicates.add(cb.equal(root.get("materialId"), materialId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<PurchaseOrder> result = orderRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(toPurchaseVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    @Transactional
    public PurchaseVo create(PurchaseSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Supplier supplier = archiveService.requireSupplier(request.supplierId(), current);
        // 锁定材料行：与材料改名/改单位校验串行化，避免并发下引用创建越过一致性校验
        MaterialArchive material = archiveService.requireMaterialForUpdate(request.materialId(), current);
        validatePair(supplier, material);
        validatePriceAndQuantity(request.quantity(), request.unitPrice());
        validateDates(request.orderDate(), request.expectedDate());
        PurchaseOrder order = new PurchaseOrder();
        order.setTenantId(tenantId);
        order.setSiteId(material.getSiteId());
        order.setOrderNo(generateOrderNo(tenantId));
        order.setSupplierId(supplier.getId());
        order.setMaterialId(material.getId());
        order.setQuantity(request.quantity());
        order.setUnitPrice(request.unitPrice());
        order.setOrderDate(request.orderDate());
        order.setExpectedDate(request.expectedDate());
        order.setStatus("DRAFT");
        order.setRemark(trimToNull(request.remark()));
        order.setCreatedBy(current.getId());
        order.setUpdatedBy(current.getId());
        orderRepository.save(order);
        return toPurchaseVoList(List.of(order)).get(0);
    }

    @Transactional
    public PurchaseVo update(Long id, PurchaseSaveRequest request) {
        LoginUser current = scopeService.current();
        // 全局加锁顺序：材料档案 -> 采购订单 -> 到货预约（先锁材料再锁订单，避免与过磅交叉持锁死锁）
        Supplier supplier = archiveService.requireSupplier(request.supplierId(), current);
        MaterialArchive material = archiveService.requireMaterialForUpdate(request.materialId(), current);
        PurchaseOrder order = requirePurchaseOrder(id, current);
        if (!"DRAFT".equals(order.getStatus())) {
            throw BizException.badRequest("仅草稿采购订单可编辑");
        }
        validatePair(supplier, material);
        validatePriceAndQuantity(request.quantity(), request.unitPrice());
        validateDates(request.orderDate(), request.expectedDate());
        order.setSupplierId(supplier.getId());
        order.setMaterialId(material.getId());
        order.setSiteId(material.getSiteId());
        order.setQuantity(request.quantity());
        order.setUnitPrice(request.unitPrice());
        order.setOrderDate(request.orderDate());
        order.setExpectedDate(request.expectedDate());
        order.setRemark(trimToNull(request.remark()));
        order.setUpdatedBy(current.getId());
        orderRepository.save(order);
        return toPurchaseVoList(List.of(order)).get(0);
    }

    @Transactional
    public PurchaseVo confirm(Long id) {
        return transition(id, "DRAFT", "CONFIRMED", "仅草稿采购订单可下单确认");
    }

    @Transactional
    public PurchaseVo complete(Long id) {
        return transition(id, "ARRIVED", "COMPLETED", "仅已到货采购订单可完成");
    }

    @Transactional
    public PurchaseVo cancel(Long id) {
        LoginUser current = scopeService.current();
        PurchaseOrder order = requirePurchaseOrder(id, current);
        if (!"DRAFT".equals(order.getStatus()) && !"CONFIRMED".equals(order.getStatus())) {
            throw BizException.badRequest("仅草稿或已下单采购订单可取消");
        }
        order.setStatus("CANCELLED");
        order.setUpdatedBy(current.getId());
        orderRepository.save(order);
        // 取消采购订单时同步取消其待预约到货的预约（订单行与预约行均加写锁，避免并发重复取消/状态覆盖）
        List<ArrivalAppointment> plannedAppointments = appointmentRepository
                .findByTenantIdAndPurchaseOrderIdAndStatusForUpdate(order.getTenantId(), order.getId(), "PLANNED");
        if (!plannedAppointments.isEmpty()) {
            for (ArrivalAppointment appointment : plannedAppointments) {
                appointment.setStatus("CANCELLED");
                appointment.setUpdatedBy(current.getId());
            }
            appointmentRepository.saveAll(plannedAppointments);
        }
        return toPurchaseVoList(List.of(order)).get(0);
    }

    private PurchaseVo transition(Long id, String from, String to, String error) {
        LoginUser current = scopeService.current();
        PurchaseOrder order = requirePurchaseOrder(id, current);
        if (!from.equals(order.getStatus())) {
            throw BizException.badRequest(error);
        }
        order.setStatus(to);
        order.setUpdatedBy(current.getId());
        orderRepository.save(order);
        return toPurchaseVoList(List.of(order)).get(0);
    }

    public PurchaseOrder requirePurchaseOrder(Long id, LoginUser current) {
        // 悲观写锁：确认/取消/完成/预约/过磅等状态流转串行化
        PurchaseOrder order = orderRepository.findByIdAndTenantIdForUpdate(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("采购订单不存在"));
        scopeService.assertSiteAccess(current, order.getSiteId());
        return order;
    }

    public PageResult<AppointmentVo> appointmentPage(int page, int size, Long purchaseOrderId, String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<ArrivalAppointment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (!current.isAllScope()) {
                predicates.add(current.getSiteId() == null ? cb.disjunction()
                        : cb.equal(root.get("siteId"), current.getSiteId()));
            }
            if (purchaseOrderId != null) {
                predicates.add(cb.equal(root.get("purchaseOrderId"), purchaseOrderId));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<ArrivalAppointment> result = appointmentRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.DESC, "appointmentTime", "id")));
        return PageResult.of(toAppointmentVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    @Transactional
    public AppointmentVo createAppointment(AppointmentCreateRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        // 全局锁顺序：材料档案 -> 采购订单 -> 到货预约。
        // 预约插入时外键检查会隐式对 material_id/purchase_order_id 加 FOR KEY SHARE 锁，
        // 必须先显式锁材料再锁订单，避免与过磅/采购编辑（材料 -> 订单）交叉持锁死锁。
        PurchaseOrderRepository.OrderMaterialRef orderRef = orderRepository
                .findMaterialRefByIdAndTenantId(request.purchaseOrderId(), tenantId)
                .orElseThrow(() -> BizException.notFound("采购订单不存在"));
        scopeService.assertSiteAccess(current, orderRef.getSiteId());
        MaterialArchive material = archiveService.requireMaterialForUpdate(orderRef.getMaterialId(), current);
        PurchaseOrder order = requirePurchaseOrder(request.purchaseOrderId(), current);
        // 锁内复核：等待锁期间草稿订单可能被改材料并确认，若仍按旧材料插入预约会对新材料产生隐式外键锁，
        // 与「材料 -> 订单」路径形成死锁；材料不一致时直接拒绝，由调用方刷新后按新材料重新加锁重试。
        if (!order.getMaterialId().equals(material.getId())) {
            throw BizException.conflict("采购订单材料已变更，请刷新后重试");
        }
        if (!"CONFIRMED".equals(order.getStatus())) {
            throw BizException.badRequest("仅已下单确认的采购订单可创建到货预约");
        }
        ArrivalAppointment appointment = new ArrivalAppointment();
        appointment.setTenantId(tenantId);
        appointment.setSiteId(order.getSiteId());
        appointment.setAppointmentNo(generateAppointmentNo(tenantId));
        appointment.setPurchaseOrderId(order.getId());
        appointment.setSupplierId(order.getSupplierId());
        appointment.setMaterialId(order.getMaterialId());
        appointment.setAppointmentTime(request.appointmentTime());
        appointment.setVehicleNo(trimToNull(request.vehicleNo()));
        appointment.setDriverName(trimToNull(request.driverName()));
        appointment.setDriverPhone(trimToNull(request.driverPhone()));
        appointment.setStatus("PLANNED");
        appointment.setRemark(trimToNull(request.remark()));
        appointment.setCreatedBy(current.getId());
        appointment.setUpdatedBy(current.getId());
        appointmentRepository.save(appointment);
        return toAppointmentVoList(List.of(appointment)).get(0);
    }

    @Transactional
    public AppointmentVo cancelAppointment(Long id) {
        LoginUser current = scopeService.current();
        ArrivalAppointment appointment = requireAppointment(id, current);
        if (!"PLANNED".equals(appointment.getStatus())) {
            throw BizException.badRequest("仅待预约到货状态可取消");
        }
        appointment.setStatus("CANCELLED");
        appointment.setUpdatedBy(current.getId());
        appointmentRepository.save(appointment);
        return toAppointmentVoList(List.of(appointment)).get(0);
    }

    public ArrivalAppointment requireAppointment(Long id, LoginUser current) {
        // 悲观写锁：取消预约/过磅推进到货状态串行化
        ArrivalAppointment appointment = appointmentRepository
                .findByIdAndTenantIdForUpdate(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("到货预约不存在"));
        scopeService.assertSiteAccess(current, appointment.getSiteId());
        return appointment;
    }

    /**
     * 无锁查询预约所属采购订单 ID（标量投影，不加载预约实体）：仅用于按全局锁顺序先锁订单再锁预约。
     */
    public Long findAppointmentOrderId(Long id, LoginUser current) {
        ArrivalAppointmentRepository.AppointmentOrderRef ref = appointmentRepository
                .findOrderRefByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("到货预约不存在"));
        scopeService.assertSiteAccess(current, ref.getSiteId());
        return ref.getPurchaseOrderId();
    }

    /**
     * 过磅单创建后推进到货预约与采购订单状态：预约 PLANNED -> ARRIVED；采购订单 CONFIRMED -> ARRIVED。
     */
    public void markArrivedOnWeigh(ArrivalAppointment appointment, PurchaseOrder order, LoginUser current) {
        if (appointment != null && "PLANNED".equals(appointment.getStatus())) {
            appointment.setStatus("ARRIVED");
            appointment.setUpdatedBy(current.getId());
            appointmentRepository.save(appointment);
        }
        if (order != null && "CONFIRMED".equals(order.getStatus())) {
            order.setStatus("ARRIVED");
            order.setUpdatedBy(current.getId());
            orderRepository.save(order);
        }
    }

    public void markCompletedOnInbound(PurchaseOrder order, LoginUser current) {
        if (order != null && ("CONFIRMED".equals(order.getStatus()) || "ARRIVED".equals(order.getStatus()))) {
            order.setStatus("COMPLETED");
            order.setUpdatedBy(current.getId());
            orderRepository.save(order);
        }
    }

    private void validatePair(Supplier supplier, MaterialArchive material) {
        if (!Objects.equals(supplier.getSiteId(), material.getSiteId())) {
            throw BizException.badRequest("供应商与材料不属于同一站点");
        }
        if (!SystemConstants.STATUS_ENABLED.equals(supplier.getStatus())) {
            throw BizException.badRequest("供应商已停用");
        }
        if (!SystemConstants.STATUS_ENABLED.equals(material.getStatus())) {
            throw BizException.badRequest("材料档案已停用");
        }
    }

    private void validatePriceAndQuantity(BigDecimal quantity, BigDecimal unitPrice) {
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("采购数量必须大于 0");
        }
        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw BizException.badRequest("采购单价不能为负数");
        }
    }

    private void validateDates(LocalDate orderDate, LocalDate expectedDate) {
        if (orderDate != null && expectedDate != null && expectedDate.isBefore(orderDate)) {
            throw BizException.badRequest("预计到货日期不能早于下单日期");
        }
    }

    private List<PurchaseVo> toPurchaseVoList(List<PurchaseOrder> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        Map<Long, Supplier> supplierMap = supplierRepository.findAllById(
                        orders.stream().map(PurchaseOrder::getSupplierId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Supplier::getId, Function.identity()));
        Map<Long, MaterialArchive> materialMap = materialRepository.findAllById(
                        orders.stream().map(PurchaseOrder::getMaterialId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(MaterialArchive::getId, Function.identity()));
        return orders.stream().map(o -> {
            Supplier supplier = supplierMap.get(o.getSupplierId());
            MaterialArchive material = materialMap.get(o.getMaterialId());
            return new PurchaseVo(o.getId(), o.getSiteId(), o.getOrderNo(), o.getSupplierId(),
                    supplier == null ? null : supplier.getName(), o.getMaterialId(),
                    material == null ? null : material.getMaterialName(),
                    material == null ? null : material.getUnit(), o.getQuantity(), o.getUnitPrice(),
                    o.getOrderDate(), o.getExpectedDate(), o.getStatus(), o.getRemark(), o.getCreatedAt());
        }).toList();
    }

    private List<AppointmentVo> toAppointmentVoList(List<ArrivalAppointment> appointments) {
        if (appointments.isEmpty()) {
            return List.of();
        }
        Map<Long, PurchaseOrder> orderMap = orderRepository.findAllById(
                        appointments.stream().map(ArrivalAppointment::getPurchaseOrderId).filter(Objects::nonNull)
                                .distinct().toList())
                .stream().collect(Collectors.toMap(PurchaseOrder::getId, Function.identity()));
        Map<Long, Supplier> supplierMap = supplierRepository.findAllById(
                        appointments.stream().map(ArrivalAppointment::getSupplierId).filter(Objects::nonNull)
                                .distinct().toList())
                .stream().collect(Collectors.toMap(Supplier::getId, Function.identity()));
        Map<Long, MaterialArchive> materialMap = materialRepository.findAllById(
                        appointments.stream().map(ArrivalAppointment::getMaterialId).filter(Objects::nonNull)
                                .distinct().toList())
                .stream().collect(Collectors.toMap(MaterialArchive::getId, Function.identity()));
        return appointments.stream().map(a -> {
            PurchaseOrder order = orderMap.get(a.getPurchaseOrderId());
            Supplier supplier = supplierMap.get(a.getSupplierId());
            MaterialArchive material = materialMap.get(a.getMaterialId());
            return new AppointmentVo(a.getId(), a.getSiteId(), a.getAppointmentNo(), a.getPurchaseOrderId(),
                    order == null ? null : order.getOrderNo(), a.getSupplierId(),
                    supplier == null ? null : supplier.getName(), a.getMaterialId(),
                    material == null ? null : material.getMaterialName(), a.getAppointmentTime(),
                    a.getVehicleNo(), a.getDriverName(), a.getDriverPhone(), a.getStatus(), a.getRemark(),
                    a.getCreatedAt());
        }).toList();
    }

    private String generateOrderNo(long tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "PO-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!orderRepository.existsByTenantIdAndOrderNo(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成采购单号失败，请重试");
    }

    private String generateAppointmentNo(long tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "AP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!appointmentRepository.existsByTenantIdAndAppointmentNo(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成预约单号失败，请重试");
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
