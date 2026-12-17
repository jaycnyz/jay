package com.concrete.platform.modules.system.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.system.dto.DictDtos.DictItemSaveRequest;
import com.concrete.platform.modules.system.dto.DictDtos.DictItemVo;
import com.concrete.platform.modules.system.dto.DictDtos.DictTypeSaveRequest;
import com.concrete.platform.modules.system.dto.DictDtos.DictTypeVo;
import com.concrete.platform.modules.system.service.DictService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system")
public class DictController {

    private final DictService dictService;

    public DictController(DictService dictService) {
        this.dictService = dictService;
    }

    @GetMapping("/dict-types")
    @PreAuthorize("hasAuthority('system:dict:list')")
    public ApiResponse<List<DictTypeVo>> listTypes(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(dictService.listTypes(keyword));
    }

    @PostMapping("/dict-types")
    @PreAuthorize("hasAuthority('system:dict:create')")
    @Audit(module = "数据字典", action = "新增字典类型")
    public ApiResponse<DictTypeVo> createType(@Valid @RequestBody DictTypeSaveRequest request) {
        return ApiResponse.ok(dictService.createType(request));
    }

    @PutMapping("/dict-types/{id}")
    @PreAuthorize("hasAuthority('system:dict:update')")
    @Audit(module = "数据字典", action = "编辑字典类型")
    public ApiResponse<DictTypeVo> updateType(@PathVariable Long id, @Valid @RequestBody DictTypeSaveRequest request) {
        return ApiResponse.ok(dictService.updateType(id, request));
    }

    @DeleteMapping("/dict-types/{id}")
    @PreAuthorize("hasAuthority('system:dict:delete')")
    @Audit(module = "数据字典", action = "删除字典类型")
    public ApiResponse<Void> deleteType(@PathVariable Long id) {
        dictService.deleteType(id);
        return ApiResponse.ok();
    }

    @GetMapping("/dict-types/{typeId}/items")
    @PreAuthorize("hasAuthority('system:dict:list')")
    public ApiResponse<List<DictItemVo>> listItems(@PathVariable Long typeId) {
        return ApiResponse.ok(dictService.listItems(typeId));
    }

    @PostMapping("/dict-types/{typeId}/items")
    @PreAuthorize("hasAuthority('system:dict:item:create')")
    @Audit(module = "数据字典", action = "新增字典项")
    public ApiResponse<DictItemVo> createItem(@PathVariable Long typeId,
                                              @Valid @RequestBody DictItemSaveRequest request) {
        return ApiResponse.ok(dictService.createItem(typeId, request));
    }

    @PutMapping("/dict-items/{itemId}")
    @PreAuthorize("hasAuthority('system:dict:item:update')")
    @Audit(module = "数据字典", action = "编辑字典项")
    public ApiResponse<DictItemVo> updateItem(@PathVariable Long itemId,
                                              @Valid @RequestBody DictItemSaveRequest request) {
        return ApiResponse.ok(dictService.updateItem(itemId, request));
    }

    @DeleteMapping("/dict-items/{itemId}")
    @PreAuthorize("hasAuthority('system:dict:item:delete')")
    @Audit(module = "数据字典", action = "删除字典项")
    public ApiResponse<Void> deleteItem(@PathVariable Long itemId) {
        dictService.deleteItem(itemId);
        return ApiResponse.ok();
    }

    @GetMapping("/dicts/{code}/items")
    public ApiResponse<List<DictItemVo>> itemsByCode(@PathVariable String code) {
        return ApiResponse.ok(dictService.itemsByCode(code));
    }
}
