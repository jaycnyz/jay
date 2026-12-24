<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="供应商档案" name="supplier">
          <div class="toolbar">
            <el-input v-model="supplierQuery.keyword" placeholder="供应商编码 / 名称" clearable style="width: 210px" @keyup.enter="loadSuppliers(1)" />
            <el-select v-model="supplierQuery.status" placeholder="全部状态" clearable style="width: 130px">
              <el-option label="启用" value="ENABLED" />
              <el-option label="停用" value="DISABLED" />
            </el-select>
            <el-button type="primary" @click="loadSuppliers(1)">查询</el-button>
            <el-button @click="resetSupplierQuery">重置</el-button>
            <span class="spacer" />
            <el-button v-if="auth.hasPerm('m4:supplier:create')" type="primary" :icon="Plus" @click="openSupplierCreate">新增供应商</el-button>
          </div>
          <el-table v-loading="supplierLoading" :data="suppliers" border stripe>
            <el-table-column prop="code" label="供应商编码" min-width="120" />
            <el-table-column prop="name" label="供应商名称" min-width="160" />
            <el-table-column prop="contactName" label="联系人" width="100">
              <template #default="{ row }">{{ row.contactName || '-' }}</template>
            </el-table-column>
            <el-table-column prop="contactPhone" label="联系电话" width="130">
              <template #default="{ row }">{{ row.contactPhone || '-' }}</template>
            </el-table-column>
            <el-table-column prop="address" label="地址" min-width="160">
              <template #default="{ row }">{{ row.address || '-' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="130">
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m4:supplier:update')" link type="primary" @click="openSupplierEdit(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="supplierQuery.page"
              v-model:page-size="supplierQuery.size"
              :total="supplierTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadSuppliers()"
              @size-change="loadSuppliers(1)"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="材料档案" name="material">
          <el-alert type="info" :closable="false" class="rule-tip"
            title="材料名称与可选编码和 M3 配方/材料单价保持一致；假设单仓（站点级）与单计量单位，数量按档案单位记录，不做多仓库/多计量单位换算。" />
          <div class="toolbar">
            <el-input v-model="materialQuery.keyword" placeholder="材料名称 / 编码" clearable style="width: 210px" @keyup.enter="loadMaterials(1)" />
            <el-select v-model="materialQuery.materialType" placeholder="全部类别" clearable style="width: 130px">
              <el-option v-for="t in materialTypes" :key="t.value" :label="t.label" :value="t.value" />
            </el-select>
            <el-select v-model="materialQuery.status" placeholder="全部状态" clearable style="width: 120px">
              <el-option label="启用" value="ENABLED" />
              <el-option label="停用" value="DISABLED" />
            </el-select>
            <el-button type="primary" @click="loadMaterials(1)">查询</el-button>
            <el-button @click="resetMaterialQuery">重置</el-button>
            <span class="spacer" />
            <el-button v-if="auth.hasPerm('m4:material:create')" type="primary" :icon="Plus" @click="openMaterialCreate">新增材料档案</el-button>
          </div>
          <el-table v-loading="materialLoading" :data="materials" border stripe>
            <el-table-column prop="materialName" label="材料名称" min-width="140" />
            <el-table-column prop="materialCode" label="材料编码" min-width="110">
              <template #default="{ row }">{{ row.materialCode || '-' }}</template>
            </el-table-column>
            <el-table-column label="类别" width="110">
              <template #default="{ row }">{{ materialTypeLabel(row.materialType) }}</template>
            </el-table-column>
            <el-table-column prop="unit" label="计量单位" width="90" />
            <el-table-column prop="safetyStock" label="安全库存" width="110" />
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="130">
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m4:material:update')" link type="primary" @click="openMaterialEdit(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="materialQuery.page"
              v-model:page-size="materialQuery.size"
              :total="materialTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadMaterials()"
              @size-change="loadMaterials(1)"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="supplierDialogVisible" :title="supplierEditingId ? '编辑供应商' : '新增供应商'" width="560px" destroy-on-close>
      <el-form ref="supplierFormRef" :model="supplierForm" :rules="supplierRules" label-width="100px">
        <el-form-item v-if="isAdmin && !supplierEditingId" label="所属站点" prop="siteId">
          <el-select v-model="supplierForm.siteId" placeholder="默认首个站点" clearable style="width: 100%">
            <el-option v-for="org in siteOptions" :key="org.id" :label="org.name" :value="org.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="供应商编码" prop="code">
          <el-input v-model="supplierForm.code" placeholder="如 SUP-001" />
        </el-form-item>
        <el-form-item label="供应商名称" prop="name">
          <el-input v-model="supplierForm.name" />
        </el-form-item>
        <el-form-item label="联系人" prop="contactName">
          <el-input v-model="supplierForm.contactName" />
        </el-form-item>
        <el-form-item label="联系电话" prop="contactPhone">
          <el-input v-model="supplierForm.contactPhone" />
        </el-form-item>
        <el-form-item label="地址" prop="address">
          <el-input v-model="supplierForm.address" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="supplierForm.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="supplierForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="supplierDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitSupplier">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="materialDialogVisible" :title="materialEditingId ? '编辑材料档案' : '新增材料档案'" width="560px" destroy-on-close>
      <el-form ref="materialFormRef" :model="materialForm" :rules="materialRules" label-width="100px">
        <el-form-item v-if="isAdmin && !materialEditingId" label="所属站点" prop="siteId">
          <el-select v-model="materialForm.siteId" placeholder="默认首个站点" clearable style="width: 100%">
            <el-option v-for="org in siteOptions" :key="org.id" :label="org.name" :value="org.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="材料名称" prop="materialName">
          <el-input v-model="materialForm.materialName" placeholder="需与 M3 配方、材料单价名称一致，如 水泥 / 砂 / 碎石 / 水 / 减水剂" />
        </el-form-item>
        <el-form-item label="材料编码" prop="materialCode">
          <el-input v-model="materialForm.materialCode" placeholder="可选，Q-11 编码标准待定" />
        </el-form-item>
        <el-form-item label="类别" prop="materialType">
          <el-select v-model="materialForm.materialType" style="width: 100%">
            <el-option v-for="t in materialTypes" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="计量单位" prop="unit">
          <el-input v-model="materialForm.unit" placeholder="默认 吨；倒冲支持 kg/千克/公斤、吨/t/ton" />
        </el-form-item>
        <el-form-item label="安全库存" prop="safetyStock">
          <el-input-number v-model="materialForm.safetyStock" :min="0" :precision="3" style="width: 100%" />
          <span class="form-tip">库存低于安全库存时在库存台账预警</span>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="materialForm.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="materialForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="materialDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitMaterial">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createMaterial,
  createSupplier,
  fetchMaterials,
  fetchSuppliers,
  updateMaterial,
  updateSupplier,
  type MaterialItem,
  type SupplierItem
} from '@/api/m4'
import { fetchOrgOptions, type OrgOption } from '@/api/system'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const isAdmin = computed(() => auth.roles.includes('ADMIN'))
const activeTab = ref('supplier')
const siteOptions = ref<OrgOption[]>([])
const submitting = ref(false)

const materialTypes = [
  { label: '水泥', value: 'CEMENT' },
  { label: '砂', value: 'SAND' },
  { label: '石', value: 'STONE' },
  { label: '水', value: 'WATER' },
  { label: '外加剂', value: 'ADMIXTURE' },
  { label: '矿物掺合料', value: 'MINERAL' },
  { label: '其他', value: 'OTHER' }
]
function materialTypeLabel(type?: string): string {
  if (!type) return '-'
  return materialTypes.find((t) => t.value === type)?.label || type
}

// ---------- 供应商 ----------
const supplierLoading = ref(false)
const suppliers = ref<SupplierItem[]>([])
const supplierTotal = ref(0)
const supplierQuery = reactive({ page: 1, size: 10, keyword: '', status: '' })

async function loadSuppliers(page?: number) {
  if (page) supplierQuery.page = page
  supplierLoading.value = true
  try {
    const result = await fetchSuppliers({
      page: supplierQuery.page,
      size: supplierQuery.size,
      keyword: supplierQuery.keyword || undefined,
      status: supplierQuery.status || undefined
    })
    suppliers.value = result.list
    supplierTotal.value = result.total
  } finally {
    supplierLoading.value = false
  }
}
function resetSupplierQuery() {
  supplierQuery.keyword = ''
  supplierQuery.status = ''
  loadSuppliers(1)
}

const supplierDialogVisible = ref(false)
const supplierEditingId = ref<number | null>(null)
const supplierFormRef = ref<FormInstance>()
const supplierForm = reactive({
  siteId: undefined as number | undefined,
  code: '',
  name: '',
  contactName: '',
  contactPhone: '',
  address: '',
  status: 'ENABLED',
  remark: ''
})
const supplierRules: FormRules = {
  code: [{ required: true, message: '请输入供应商编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入供应商名称', trigger: 'blur' }]
}

function openSupplierCreate() {
  supplierEditingId.value = null
  supplierForm.siteId = undefined
  supplierForm.code = ''
  supplierForm.name = ''
  supplierForm.contactName = ''
  supplierForm.contactPhone = ''
  supplierForm.address = ''
  supplierForm.status = 'ENABLED'
  supplierForm.remark = ''
  supplierDialogVisible.value = true
}
function openSupplierEdit(row: SupplierItem) {
  supplierEditingId.value = row.id
  supplierForm.siteId = row.siteId
  supplierForm.code = row.code
  supplierForm.name = row.name
  supplierForm.contactName = row.contactName || ''
  supplierForm.contactPhone = row.contactPhone || ''
  supplierForm.address = row.address || ''
  supplierForm.status = row.status
  supplierForm.remark = row.remark || ''
  supplierDialogVisible.value = true
}
async function submitSupplier() {
  if (!supplierFormRef.value) return
  const valid = await supplierFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const payload = {
      siteId: supplierEditingId.value ? undefined : supplierForm.siteId,
      code: supplierForm.code.trim(),
      name: supplierForm.name.trim(),
      contactName: supplierForm.contactName || undefined,
      contactPhone: supplierForm.contactPhone || undefined,
      address: supplierForm.address || undefined,
      status: supplierForm.status,
      remark: supplierForm.remark || undefined
    }
    if (supplierEditingId.value) {
      await updateSupplier(supplierEditingId.value, payload)
      ElMessage.success('供应商已更新')
    } else {
      await createSupplier(payload)
      ElMessage.success('供应商已创建')
    }
    supplierDialogVisible.value = false
    await loadSuppliers()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 材料档案 ----------
const materialLoading = ref(false)
const materials = ref<MaterialItem[]>([])
const materialTotal = ref(0)
const materialQuery = reactive({ page: 1, size: 10, keyword: '', materialType: '', status: '' })

async function loadMaterials(page?: number) {
  if (page) materialQuery.page = page
  materialLoading.value = true
  try {
    const result = await fetchMaterials({
      page: materialQuery.page,
      size: materialQuery.size,
      keyword: materialQuery.keyword || undefined,
      materialType: materialQuery.materialType || undefined,
      status: materialQuery.status || undefined
    })
    materials.value = result.list
    materialTotal.value = result.total
  } finally {
    materialLoading.value = false
  }
}
function resetMaterialQuery() {
  materialQuery.keyword = ''
  materialQuery.materialType = ''
  materialQuery.status = ''
  loadMaterials(1)
}

const materialDialogVisible = ref(false)
const materialEditingId = ref<number | null>(null)
const materialFormRef = ref<FormInstance>()
const materialForm = reactive({
  siteId: undefined as number | undefined,
  materialName: '',
  materialCode: '',
  unit: '吨',
  materialType: 'CEMENT',
  safetyStock: 0,
  status: 'ENABLED',
  remark: ''
})
const materialRules: FormRules = {
  materialName: [{ required: true, message: '请输入材料名称', trigger: 'blur' }],
  materialType: [{ required: true, message: '请选择材料类别', trigger: 'change' }]
}

function openMaterialCreate() {
  materialEditingId.value = null
  materialForm.siteId = undefined
  materialForm.materialName = ''
  materialForm.materialCode = ''
  materialForm.unit = '吨'
  materialForm.materialType = 'CEMENT'
  materialForm.safetyStock = 0
  materialForm.status = 'ENABLED'
  materialForm.remark = ''
  materialDialogVisible.value = true
}
function openMaterialEdit(row: MaterialItem) {
  materialEditingId.value = row.id
  materialForm.siteId = row.siteId
  materialForm.materialName = row.materialName
  materialForm.materialCode = row.materialCode || ''
  materialForm.unit = row.unit || '吨'
  materialForm.materialType = row.materialType || 'OTHER'
  materialForm.safetyStock = row.safetyStock
  materialForm.status = row.status
  materialForm.remark = row.remark || ''
  materialDialogVisible.value = true
}
async function submitMaterial() {
  if (!materialFormRef.value) return
  const valid = await materialFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const payload = {
      siteId: materialEditingId.value ? undefined : materialForm.siteId,
      materialName: materialForm.materialName.trim(),
      materialCode: materialForm.materialCode || undefined,
      unit: materialForm.unit || '吨',
      materialType: materialForm.materialType,
      safetyStock: materialForm.safetyStock,
      status: materialForm.status,
      remark: materialForm.remark || undefined
    }
    if (materialEditingId.value) {
      await updateMaterial(materialEditingId.value, payload)
      ElMessage.success('材料档案已更新')
    } else {
      await createMaterial(payload)
      ElMessage.success('材料档案已创建')
    }
    materialDialogVisible.value = false
    await loadMaterials()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadSuppliers(), loadMaterials()])
  if (isAdmin.value) {
    fetchOrgOptions('SITE').then((data) => (siteOptions.value = data)).catch(() => undefined)
  }
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 14px;
}
</style>
