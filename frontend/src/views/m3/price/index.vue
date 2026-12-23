<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="材料名称 / 编码" clearable style="width: 220px" @keyup.enter="loadData(1)" />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
          <el-option label="启用" value="ENABLED" />
          <el-option label="停用" value="DISABLED" />
        </el-select>
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m3:price:create')" type="primary" :icon="Plus" @click="openCreate">新增材料单价</el-button>
      </div>

      <el-alert type="info" :closable="false" class="rule-tip"
        title="材料参考单价按站点维护，单位：元/吨。仅用于 M3 单方材料成本测算（Q-09 成本口径未定，仅材料成本）；单价调整会进入操作审计。" />

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="materialName" label="材料名称" min-width="150" />
        <el-table-column prop="materialCode" label="材料编码" min-width="120">
          <template #default="{ row }">{{ row.materialCode || '-' }}</template>
        </el-table-column>
        <el-table-column label="材料类型" width="120">
          <template #default="{ row }">{{ materialTypeLabel(row.materialType) }}</template>
        </el-table-column>
        <el-table-column label="参考单价(元/吨)" width="140">
          <template #default="{ row }">{{ row.unitPrice }}</template>
        </el-table-column>
        <el-table-column label="状态" width="85">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="150">
          <template #default="{ row }">{{ row.remark || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button v-if="auth.hasPerm('m3:price:update')" link type="primary" @click="openEdit(row)">调价/编辑</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pagination-bar">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="loadData()"
          @size-change="loadData(1)"
        />
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId ? '调整材料单价' : '新增材料单价'" width="560px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item v-if="isAdmin && !editingId" label="所属站点" prop="siteId">
          <el-select v-model="form.siteId" placeholder="默认首个站点" clearable style="width: 100%">
            <el-option v-for="org in siteOptions" :key="org.id" :label="org.name" :value="org.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="材料名称" prop="materialName">
          <el-input v-model="form.materialName" placeholder="如 水泥 / 砂 / 碎石 / 水 / 减水剂" />
        </el-form-item>
        <el-form-item label="材料编码" prop="materialCode">
          <el-input v-model="form.materialCode" placeholder="可选，Q-11 编码标准待定" />
        </el-form-item>
        <el-form-item label="材料类型" prop="materialType">
          <el-select v-model="form.materialType" style="width: 100%">
            <el-option v-for="t in materialTypes" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="参考单价" prop="unitPrice">
          <el-input-number v-model="form.unitPrice" :min="0" :precision="2" style="width: 100%" />
          <span class="form-tip">元/吨</span>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { createMaterialPrice, fetchMaterialPrices, updateMaterialPrice, type MaterialPriceItem } from '@/api/m3'
import { fetchOrgOptions, type OrgOption } from '@/api/system'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const isAdmin = computed(() => auth.roles.includes('ADMIN'))
const loading = ref(false)
const rows = ref<MaterialPriceItem[]>([])
const total = ref(0)
const siteOptions = ref<OrgOption[]>([])
const query = reactive({ page: 1, size: 10, keyword: '', status: '' })

const materialTypes = [
  { label: '水泥', value: 'CEMENT' },
  { label: '砂', value: 'SAND' },
  { label: '石', value: 'STONE' },
  { label: '水', value: 'WATER' },
  { label: '外加剂', value: 'ADMIXTURE' },
  { label: '矿物掺合料', value: 'MINERAL' },
  { label: '其他', value: 'OTHER' }
]

function materialTypeLabel(type: string): string {
  return materialTypes.find((t) => t.value === type)?.label || type
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchMaterialPrices({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      status: query.status || undefined
    })
    rows.value = result.list
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.status = ''
  loadData(1)
}

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  siteId: undefined as number | undefined,
  materialName: '',
  materialCode: '',
  materialType: 'CEMENT',
  unitPrice: 0,
  status: 'ENABLED',
  remark: ''
})
const rules: FormRules = {
  materialName: [{ required: true, message: '请输入材料名称', trigger: 'blur' }],
  unitPrice: [{ required: true, message: '请输入参考单价', trigger: 'blur' }]
}

function openCreate() {
  editingId.value = null
  form.siteId = undefined
  form.materialName = ''
  form.materialCode = ''
  form.materialType = 'CEMENT'
  form.unitPrice = 0
  form.status = 'ENABLED'
  form.remark = ''
  dialogVisible.value = true
}

function openEdit(row: MaterialPriceItem) {
  editingId.value = row.id
  form.siteId = row.siteId
  form.materialName = row.materialName
  form.materialCode = row.materialCode || ''
  form.materialType = row.materialType
  form.unitPrice = row.unitPrice
  form.status = row.status
  form.remark = row.remark || ''
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const payload = {
      siteId: editingId.value ? undefined : form.siteId,
      materialName: form.materialName.trim(),
      materialCode: form.materialCode || undefined,
      materialType: form.materialType,
      unitPrice: form.unitPrice,
      status: form.status,
      remark: form.remark || undefined
    }
    if (editingId.value) {
      await updateMaterialPrice(editingId.value, payload)
      ElMessage.success('单价已调整')
    } else {
      await createMaterialPrice(payload)
      ElMessage.success('材料单价已创建')
    }
    dialogVisible.value = false
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await loadData()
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
