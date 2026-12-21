<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="合同编号 / 名称" clearable style="width: 220px" @keyup.enter="loadData(1)" />
        <el-select v-model="query.customerId" placeholder="全部客户" clearable filterable style="width: 180px">
          <el-option v-for="c in customerOptions" :key="c.id" :label="`${c.name}（${c.code}）`" :value="c.id" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
          <el-option v-for="s in statusOptions" :key="s.value" :label="s.label" :value="s.value" />
        </el-select>
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m1:contract:create')" type="primary" :icon="Plus" @click="openCreate">新增合同</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="contractNo" label="合同编号" min-width="140" />
        <el-table-column prop="name" label="合同名称" min-width="150" />
        <el-table-column prop="customerName" label="客户" min-width="130" />
        <el-table-column prop="totalVolume" label="合同方量(m³)" min-width="110" />
        <el-table-column prop="settlementMethod" label="结算方式" min-width="120">
          <template #default="{ row }">{{ row.settlementMethod || '-' }}</template>
        </el-table-column>
        <el-table-column label="有效期" min-width="190">
          <template #default="{ row }">{{ row.startDate || '-' }} ~ {{ row.endDate || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="290" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
            <el-button v-if="auth.hasPerm('m1:contract:update') && row.status !== 'TERMINATED'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="auth.hasPerm('m1:contract:price') && row.status === 'ACTIVE'" link type="primary" @click="openAdjust(row)">调价</el-button>
            <el-button v-if="auth.hasPerm('m1:contract:status') && row.status === 'DRAFT'" link type="success" @click="onActivate(row)">生效</el-button>
            <el-button v-if="auth.hasPerm('m1:contract:status') && row.status !== 'TERMINATED'" link type="danger" @click="onInvalidate(row)">失效</el-button>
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

    <el-dialog v-model="createVisible" title="新增合同" width="720px" destroy-on-close>
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="96px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="客户" prop="customerId">
              <el-select v-model="createForm.customerId" placeholder="请选择客户" filterable style="width: 100%">
                <el-option v-for="c in customerOptions" :key="c.id" :label="`${c.name}（${c.code}）`" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="合同编号" prop="contractNo">
              <el-input v-model="createForm.contractNo" placeholder="如 HT-2026-001" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="合同名称" prop="name">
          <el-input v-model="createForm.name" placeholder="请输入合同名称" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="合同方量" prop="totalVolume">
              <el-input-number v-model="createForm.totalVolume" :min="0.01" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结算方式" prop="settlementMethod">
              <el-input v-model="createForm.settlementMethod" placeholder="按合同约定填写" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="开始日期" prop="startDate">
              <el-date-picker v-model="createForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结束日期" prop="endDate">
              <el-date-picker v-model="createForm.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="初始价格">
          <div class="price-editor">
            <div v-for="(item, index) in createForm.initialPrices" :key="index" class="price-row">
              <el-input v-model="item.strengthGrade" placeholder="强度等级，如 C30" style="width: 180px" />
              <el-input-number v-model="item.unitPrice" :min="0" :precision="2" placeholder="单价（元/m³）" />
              <el-button link type="danger" :disabled="createForm.initialPrices.length <= 1" @click="createForm.initialPrices.splice(index, 1)">删除</el-button>
            </div>
            <el-button link type="primary" :icon="Plus" @click="createForm.initialPrices.push({ strengthGrade: '', unitPrice: 0 })">添加强度等级</el-button>
          </div>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="createForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" title="编辑合同" width="580px" destroy-on-close>
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="96px">
        <el-form-item label="合同名称" prop="name">
          <el-input v-model="editForm.name" />
        </el-form-item>
        <el-form-item label="合同方量" prop="totalVolume">
          <el-input-number v-model="editForm.totalVolume" :min="0.01" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="结算方式" prop="settlementMethod">
          <el-input v-model="editForm.settlementMethod" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="开始日期" prop="startDate">
              <el-date-picker v-model="editForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结束日期" prop="endDate">
              <el-date-picker v-model="editForm.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="editForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="adjustVisible" title="合同调价" width="640px" destroy-on-close>
      <el-form ref="adjustFormRef" :model="adjustForm" :rules="adjustRules" label-width="96px">
        <el-form-item label="调价单号" prop="adjustmentNo">
          <el-input v-model="adjustForm.adjustmentNo" placeholder="留空自动生成" />
        </el-form-item>
        <el-form-item label="生效日期" prop="effectiveDate">
          <el-date-picker v-model="adjustForm.effectiveDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="调价原因" prop="reason">
          <el-input v-model="adjustForm.reason" placeholder="如水泥/砂石价格上涨" />
        </el-form-item>
        <el-form-item label="调价明细">
          <div class="price-editor">
            <div class="form-tip">仅填写需要调整的强度等级，未填写的强度等级沿用上一版本单价。</div>
            <div v-for="(item, index) in adjustForm.items" :key="index" class="price-row">
              <el-input v-model="item.strengthGrade" placeholder="强度等级，如 C30" style="width: 180px" />
              <el-input-number v-model="item.unitPrice" :min="0" :precision="2" placeholder="新单价" />
              <el-button link type="danger" :disabled="adjustForm.items.length <= 1" @click="adjustForm.items.splice(index, 1)">删除</el-button>
            </div>
            <el-button link type="primary" :icon="Plus" @click="adjustForm.items.push({ strengthGrade: '', unitPrice: 0 })">添加调价项</el-button>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitAdjust">确认调价</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="合同详情与价格版本" width="860px">
      <template v-if="detail">
        <el-descriptions :column="3" border>
          <el-descriptions-item label="合同编号">{{ detail.contract.contractNo }}</el-descriptions-item>
          <el-descriptions-item label="合同名称">{{ detail.contract.name }}</el-descriptions-item>
          <el-descriptions-item label="客户">{{ detail.contract.customerName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="合同方量">{{ detail.contract.totalVolume }} m³</el-descriptions-item>
          <el-descriptions-item label="结算方式">{{ detail.contract.settlementMethod || '-' }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusTag(detail.contract.status)" size="small">{{ statusLabel(detail.contract.status) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="有效期" :span="3">{{ detail.contract.startDate || '-' }} ~ {{ detail.contract.endDate || '-' }}</el-descriptions-item>
        </el-descriptions>

        <div class="section-title">价格版本（最新在前）</div>
        <el-collapse v-model="expandedVersions">
          <el-collapse-item v-for="version in detail.priceVersions" :key="version.id" :name="version.id">
            <template #title>
              <span>V{{ version.versionNo }} · {{ versionLabel(version.status) }} · {{ version.changeType === 'INITIAL' ? '初始版本' : '调价版本' }}</span>
              <span class="version-date">{{ version.effectiveFrom || '-' }} ~ {{ version.effectiveTo || '-' }}</span>
            </template>
            <el-table :data="version.items" border size="small">
              <el-table-column prop="strengthGrade" label="强度等级" />
              <el-table-column prop="unitPrice" label="单价（元/m³）" />
              <el-table-column prop="remark" label="备注">
                <template #default="{ row }">{{ row.remark || '-' }}</template>
              </el-table-column>
            </el-table>
          </el-collapse-item>
        </el-collapse>

        <div class="section-title">调价单记录</div>
        <el-table :data="detail.adjustments" border size="small">
          <el-table-column prop="adjustmentNo" label="调价单号" min-width="160" />
          <el-table-column prop="effectiveDate" label="生效日期" width="120" />
          <el-table-column prop="reason" label="调价原因" min-width="160">
            <template #default="{ row }">{{ row.reason || '-' }}</template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
        </el-table>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  activateContract,
  createContract,
  fetchContractDetail,
  fetchContracts,
  fetchCustomerOptions,
  invalidateContract,
  priceAdjustContract,
  updateContract,
  type ContractDetail,
  type ContractItem,
  type CustomerOption,
  type PriceItemPayload
} from '@/api/m1'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<ContractItem[]>([])
const total = ref(0)
const customerOptions = ref<CustomerOption[]>([])
const query = reactive({
  page: 1,
  size: 10,
  keyword: '',
  customerId: undefined as number | undefined,
  status: ''
})
const statusOptions = [
  { label: '草稿', value: 'DRAFT' },
  { label: '生效', value: 'ACTIVE' },
  { label: '失效', value: 'TERMINATED' },
  { label: '到期', value: 'EXPIRED' }
]

function statusLabel(status: string): string {
  return statusOptions.find((s) => s.value === status)?.label || status
}

function statusTag(status: string): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'ACTIVE') return 'success'
  if (status === 'DRAFT') return 'info'
  if (status === 'TERMINATED') return 'danger'
  return 'warning'
}

function versionLabel(status: string): string {
  const map: Record<string, string> = { DRAFT: '草稿', EFFECTIVE: '生效中', EXPIRED: '已失效' }
  return map[status] || status
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchContracts({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      customerId: query.customerId,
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
  query.customerId = undefined
  query.status = ''
  loadData(1)
}

const submitting = ref(false)

// 新增
const createVisible = ref(false)
const createFormRef = ref<FormInstance>()
const createForm = reactive({
  customerId: undefined as number | undefined,
  contractNo: '',
  name: '',
  totalVolume: 1000,
  settlementMethod: '',
  startDate: '',
  endDate: '',
  remark: '',
  initialPrices: [{ strengthGrade: 'C30', unitPrice: 0 }] as PriceItemPayload[]
})
const createRules: FormRules = {
  customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
  contractNo: [{ required: true, message: '请输入合同编号', trigger: 'blur' }],
  name: [{ required: true, message: '请输入合同名称', trigger: 'blur' }],
  totalVolume: [{ required: true, message: '请输入合同方量', trigger: 'blur' }]
}

function openCreate() {
  createForm.customerId = undefined
  createForm.contractNo = ''
  createForm.name = ''
  createForm.totalVolume = 1000
  createForm.settlementMethod = ''
  createForm.startDate = ''
  createForm.endDate = ''
  createForm.remark = ''
  createForm.initialPrices = [{ strengthGrade: 'C30', unitPrice: 0 }]
  createVisible.value = true
}

function normalizePrices(items: PriceItemPayload[]): PriceItemPayload[] | null {
  const result: PriceItemPayload[] = []
  const grades = new Set<string>()
  for (const item of items) {
    const grade = item.strengthGrade.trim()
    if (!grade) {
      ElMessage.warning('强度等级不能为空')
      return null
    }
    if (grades.has(grade)) {
      ElMessage.warning(`强度等级重复：${grade}`)
      return null
    }
    grades.add(grade)
    result.push({ strengthGrade: grade, unitPrice: Number(item.unitPrice) })
  }
  return result
}

async function submitCreate() {
  if (!createFormRef.value) return
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) return
  const prices = normalizePrices(createForm.initialPrices)
  if (!prices) return
  submitting.value = true
  try {
    await createContract({
      customerId: createForm.customerId,
      contractNo: createForm.contractNo.trim(),
      name: createForm.name.trim(),
      totalVolume: createForm.totalVolume,
      settlementMethod: createForm.settlementMethod || undefined,
      startDate: createForm.startDate || undefined,
      endDate: createForm.endDate || undefined,
      remark: createForm.remark || undefined,
      initialPrices: prices
    })
    ElMessage.success('合同创建成功')
    createVisible.value = false
    await loadData(1)
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// 编辑
const editVisible = ref(false)
const editingId = ref<number | null>(null)
const editFormRef = ref<FormInstance>()
const editForm = reactive({
  name: '',
  totalVolume: 1000,
  settlementMethod: '',
  startDate: '',
  endDate: '',
  remark: ''
})
const editRules: FormRules = {
  name: [{ required: true, message: '请输入合同名称', trigger: 'blur' }],
  totalVolume: [{ required: true, message: '请输入合同方量', trigger: 'blur' }]
}

function openEdit(row: ContractItem) {
  editingId.value = row.id
  editForm.name = row.name
  editForm.totalVolume = row.totalVolume
  editForm.settlementMethod = row.settlementMethod || ''
  editForm.startDate = row.startDate || ''
  editForm.endDate = row.endDate || ''
  editForm.remark = row.remark || ''
  editVisible.value = true
}

async function submitEdit() {
  if (!editFormRef.value || !editingId.value) return
  const valid = await editFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await updateContract(editingId.value, {
      name: editForm.name.trim(),
      totalVolume: editForm.totalVolume,
      settlementMethod: editForm.settlementMethod || undefined,
      startDate: editForm.startDate || undefined,
      endDate: editForm.endDate || undefined,
      remark: editForm.remark || undefined
    })
    ElMessage.success('保存成功')
    editVisible.value = false
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// 调价
const adjustVisible = ref(false)
const adjustContractId = ref<number | null>(null)
const adjustFormRef = ref<FormInstance>()
const adjustForm = reactive({
  adjustmentNo: '',
  effectiveDate: '',
  reason: '',
  items: [{ strengthGrade: '', unitPrice: 0 }] as PriceItemPayload[]
})
const adjustRules: FormRules = {
  effectiveDate: [{ required: true, message: '请选择生效日期', trigger: 'change' }]
}

function openAdjust(row: ContractItem) {
  adjustContractId.value = row.id
  adjustForm.adjustmentNo = ''
  adjustForm.effectiveDate = ''
  adjustForm.reason = ''
  adjustForm.items = [{ strengthGrade: '', unitPrice: 0 }]
  adjustVisible.value = true
}

async function submitAdjust() {
  if (!adjustFormRef.value || !adjustContractId.value) return
  const valid = await adjustFormRef.value.validate().catch(() => false)
  if (!valid) return
  const prices = normalizePrices(adjustForm.items)
  if (!prices) return
  submitting.value = true
  try {
    await priceAdjustContract(adjustContractId.value, {
      adjustmentNo: adjustForm.adjustmentNo || undefined,
      effectiveDate: adjustForm.effectiveDate,
      reason: adjustForm.reason || undefined,
      items: prices
    })
    ElMessage.success('调价成功')
    adjustVisible.value = false
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onActivate(row: ContractItem) {
  try {
    await ElMessageBox.confirm(`确认使合同「${row.name}」生效吗？`, '合同生效', { type: 'warning' })
    await activateContract(row.id)
    ElMessage.success('合同已生效')
    await loadData()
  } catch {
    // 取消或失败
  }
}

async function onInvalidate(row: ContractItem) {
  try {
    await ElMessageBox.confirm(`确认使合同「${row.name}」失效吗？失效后不可再编辑或调价。`, '合同失效', {
      type: 'warning',
      confirmButtonText: '确认失效'
    })
    await invalidateContract(row.id)
    ElMessage.success('合同已失效')
    await loadData()
  } catch {
    // 取消或失败
  }
}

// 详情
const detailVisible = ref(false)
const detail = ref<ContractDetail | null>(null)
const expandedVersions = ref<number[]>([])

async function openDetail(id: number) {
  detail.value = await fetchContractDetail(id)
  expandedVersions.value = detail.value.priceVersions.length ? [detail.value.priceVersions[0].id] : []
  detailVisible.value = true
}

onMounted(async () => {
  await Promise.all([
    loadData(),
    fetchCustomerOptions().then((data) => (customerOptions.value = data)).catch(() => undefined)
  ])
})
</script>

<style scoped>
.price-editor {
  width: 100%;
}

.price-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.section-title {
  margin: 18px 0 10px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}

.version-date {
  margin-left: 16px;
  color: #6b7280;
  font-size: 12px;
}
</style>
