package com.concrete.platform.modules.system.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.framework.security.SecurityUtils;
import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.dto.DictDtos.DictItemSaveRequest;
import com.concrete.platform.modules.system.dto.DictDtos.DictItemVo;
import com.concrete.platform.modules.system.dto.DictDtos.DictTypeSaveRequest;
import com.concrete.platform.modules.system.dto.DictDtos.DictTypeVo;
import com.concrete.platform.modules.system.entity.SysDictItem;
import com.concrete.platform.modules.system.entity.SysDictType;
import com.concrete.platform.modules.system.repository.SysDictItemRepository;
import com.concrete.platform.modules.system.repository.SysDictTypeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class DictService {

    private final SysDictTypeRepository dictTypeRepository;
    private final SysDictItemRepository dictItemRepository;
    private final AppProperties appProperties;

    public DictService(SysDictTypeRepository dictTypeRepository,
                       SysDictItemRepository dictItemRepository,
                       AppProperties appProperties) {
        this.dictTypeRepository = dictTypeRepository;
        this.dictItemRepository = dictItemRepository;
        this.appProperties = appProperties;
    }

    public List<DictTypeVo> listTypes(String keyword) {
        long tenantId = appProperties.getTenant().getDefaultId();
        return dictTypeRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                .filter(t -> !StringUtils.hasText(keyword)
                        || t.getCode().toLowerCase().contains(keyword.trim().toLowerCase())
                        || t.getName().toLowerCase().contains(keyword.trim().toLowerCase()))
                .map(this::toTypeVo)
                .toList();
    }

    @Transactional
    public DictTypeVo createType(DictTypeSaveRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        long tenantId = appProperties.getTenant().getDefaultId();
        String code = request.code().trim();
        if (!code.matches("^[a-zA-Z0-9_:-]{2,64}$")) {
            throw BizException.badRequest("字典类型编码仅支持 2-64 位字母、数字、下划线、冒号或短横线");
        }
        if (dictTypeRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw BizException.conflict("字典类型编码已存在");
        }
        SysDictType type = new SysDictType();
        type.setTenantId(tenantId);
        type.setCode(code);
        type.setName(request.name().trim());
        type.setStatus(validateStatus(request.status()));
        type.setRemark(trimToNull(request.remark()));
        type.setCreatedBy(current.getId());
        type.setUpdatedBy(current.getId());
        dictTypeRepository.save(type);
        return toTypeVo(type);
    }

    @Transactional
    public DictTypeVo updateType(Long id, DictTypeSaveRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        SysDictType type = findType(id);
        String code = request.code().trim();
        if (!code.matches("^[a-zA-Z0-9_:-]{2,64}$")) {
            throw BizException.badRequest("字典类型编码仅支持 2-64 位字母、数字、下划线、冒号或短横线");
        }
        if (dictTypeRepository.existsByTenantIdAndCodeAndIdNot(type.getTenantId(), code, id)) {
            throw BizException.conflict("字典类型编码已存在");
        }
        type.setCode(code);
        type.setName(request.name().trim());
        type.setStatus(validateStatus(request.status()));
        type.setRemark(trimToNull(request.remark()));
        type.setUpdatedBy(current.getId());
        dictTypeRepository.save(type);
        return toTypeVo(type);
    }

    @Transactional
    public void deleteType(Long id) {
        SysDictType type = findType(id);
        dictTypeRepository.delete(type);
    }

    public List<DictItemVo> listItems(Long typeId) {
        findType(typeId);
        return dictItemRepository.findByDictTypeIdOrderBySortOrderAscIdAsc(typeId).stream()
                .map(this::toItemVo)
                .toList();
    }

    @Transactional
    public DictItemVo createItem(Long typeId, DictItemSaveRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        SysDictType type = findType(typeId);
        String value = request.value().trim();
        if (dictItemRepository.existsByDictTypeIdAndValue(typeId, value)) {
            throw BizException.conflict("字典项值已存在");
        }
        SysDictItem item = new SysDictItem();
        item.setTenantId(type.getTenantId());
        item.setDictTypeId(typeId);
        item.setLabel(request.label().trim());
        item.setValue(value);
        item.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        item.setStatus(validateStatus(request.status()));
        item.setRemark(trimToNull(request.remark()));
        item.setCreatedBy(current.getId());
        item.setUpdatedBy(current.getId());
        dictItemRepository.save(item);
        return toItemVo(item);
    }

    @Transactional
    public DictItemVo updateItem(Long itemId, DictItemSaveRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        SysDictItem item = dictItemRepository.findByIdAndTenantId(itemId, appProperties.getTenant().getDefaultId())
                .orElseThrow(() -> BizException.notFound("字典项不存在"));
        String value = request.value().trim();
        if (dictItemRepository.existsByDictTypeIdAndValueAndIdNot(item.getDictTypeId(), value, itemId)) {
            throw BizException.conflict("字典项值已存在");
        }
        item.setLabel(request.label().trim());
        item.setValue(value);
        item.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        item.setStatus(validateStatus(request.status()));
        item.setRemark(trimToNull(request.remark()));
        item.setUpdatedBy(current.getId());
        dictItemRepository.save(item);
        return toItemVo(item);
    }

    @Transactional
    public void deleteItem(Long itemId) {
        SysDictItem item = dictItemRepository.findByIdAndTenantId(itemId, appProperties.getTenant().getDefaultId())
                .orElseThrow(() -> BizException.notFound("字典项不存在"));
        dictItemRepository.delete(item);
    }

    /**
     * 按字典类型编码查询启用中的字典项（供各业务模块下拉使用）。
     */
    public List<DictItemVo> itemsByCode(String code) {
        SysDictType type = dictTypeRepository
                .findByTenantIdAndCode(appProperties.getTenant().getDefaultId(), code)
                .orElseThrow(() -> BizException.notFound("字典类型不存在"));
        if (!SystemConstants.STATUS_ENABLED.equals(type.getStatus())) {
            return List.of();
        }
        return dictItemRepository
                .findByDictTypeIdAndStatusOrderBySortOrderAscIdAsc(type.getId(), SystemConstants.STATUS_ENABLED)
                .stream().map(this::toItemVo).toList();
    }

    private SysDictType findType(Long id) {
        return dictTypeRepository.findByIdAndTenantId(id, appProperties.getTenant().getDefaultId())
                .orElseThrow(() -> BizException.notFound("字典类型不存在"));
    }

    private String validateStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : SystemConstants.STATUS_ENABLED;
        if (!SystemConstants.STATUSES.contains(normalized)) {
            throw BizException.badRequest("无效的状态值");
        }
        return normalized;
    }

    private DictTypeVo toTypeVo(SysDictType type) {
        return new DictTypeVo(type.getId(), type.getCode(), type.getName(), type.getStatus(),
                type.getRemark(), type.getCreatedAt());
    }

    private DictItemVo toItemVo(SysDictItem item) {
        return new DictItemVo(item.getId(), item.getDictTypeId(), item.getLabel(), item.getValue(),
                item.getSortOrder(), item.getStatus(), item.getRemark());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
