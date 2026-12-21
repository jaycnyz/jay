<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="订单编号 / 强度等级" clearable style="width: 200px" @keyup.enter="loadData(1)" />
        <el-select v-model="query.customerId" placeholder="全部客户" clearable filterable style="width: 170px">
          <el-option v-for="c in customerOptions" :key="c.id" :label="`${c.name}（${c.code}）`" :value="c.id" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
          <el-option v-for="s in statusOptions" :key="s.value" :label="s.label" :value="s.value" />
        </el-select>
        <el-date-picker
          v-model="timeRange"
          type="datetimerange"
          range-separator="至"
          start-placeholder="浇筑开始"
          end-placeholder="浇筑结束"
          style="width: 340px"
        />
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m1:order:create')" type="primary" :icon="Plus" @click="openCreate">新增订单</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="orderNo" label="订单编号" min-width="150" />
        <el-table-column prop="customerName" label="客户" min-width="120" />
        <el-table-column prop="constructionSiteName" label="工地" min-width="120" />
        <el-table-column prop="contractNo" label="合同" min-width="120">
          <template #default="{ row }">{{ row.contractNo || '-' }}</template>
        </el-table-column>
        <el-table-column prop="strengthGrade" label="强度等级" width="95" />
        <el-table-column prop="volume" label="方量(m³)" width="95" />
        <el-table-column label="浇筑时间" min-width="160">
          <template #default="{ row }">{{ formatTime(row.pouringTime) }}</template>
        </el-table-column>
        <el-table-column prop="slump" label="坍落度" width="90">
          <template #default="{ row }">{{ row.slump || '-' }}</template>
        </el-table-column>
        <el-table-column prop="pumpMethod" label="泵送方式" width="100">
          <template #default="{ row }">{{ row.pumpMethod || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="330" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openLogs(row)">留痕</el-button>
            <el-button v-if="auth.hasPerm('m1:order:change') && row.status === 'DRAFT'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="auth.hasPerm('m1:order:status') && row.status === 'DRAFT'" link type="success" @click="onTransition(row, 'confirm')">确认</el-button>
            <el-button v-if="auth.hasPerm('m1:order:status') && row.status === 'CONFIRMED'" link type="success" @click="onTransition(row, 'start')">开始</el-button>
            <el-button v-if="auth.hasPerm('m1:order:status') && row.status === 'IN_PROGRESS'" link type="success" @click="onTransition(row, 'complete')">完成</el-button>
            <el-button v-if="auth.hasPerm('m1:order:change') && canChange(row.status)" link type="primary" @click="openChange(row)">变更</el-button>
            <el-button v-if="auth.hasPerm('m1:order:change') && canVoid(row.status)" link type="danger" @click="onVoid(row)">作废</el-button>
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

    <el-dialog v-model="formVisible" :title="editingId ? '编辑订单（草稿）' : '新增要货订单'" width="660px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="96px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="客户" prop="customerId">
              <el-select v-model="form.customerId" placeholder="请选择客户" filterable style="width: 100%" @change="onCustomerChange">
                <el-option v-for="c in customerOptions" :key="c.id" :label="`${c.name}（${c.code}）`" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="工地" prop="constructionSiteId">
              <el-select v-model="form.constructionSiteId" placeholder="请先选择客户" filterable style="width: 100%">
                <el-option v-for="s in siteOptions" :key="s.id" :label="`${s.name}（${s.code}）`" :value="s.id" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="合同" prop="contractId">
              <el-select v-model="form.contractId" placeholder="可选，选择生效合同" clearable filterable style="width: 100%">
                <el-option v-for="c in contractOptions" :key="c.id" :label="`${c.contractNo} · ${c.name}`" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item v-if="!editingId" label="订单编号" prop="orderNo">
              <el-input v-model="form.orderNo" placeholder="留空自动生成" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="强度等级" prop="strengthGrade">
              <el-input v-model="form.strengthGrade" placeholder="如 C30" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="方量(m³)" prop="volume">
              <el-input-number v-model="form.volume" :min="0.01" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="浇筑时间" prop="pouringTime">
          <el-date-picker v-model="form.pouringTime" type="datetime" placeholder="选择浇筑时间" style="width: 100%" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="坍落度" prop="slump">
              <el-input v-model="form.slump" placeholder="如 180±20mm" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="泵送方式" prop="pumpMethod">
              <el-input v-model="form.pumpMethod" placeholder="如 汽车泵 / 地泵" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="特殊要求" prop="specialRequirements">
          <el-input v-model="form.specialRequirements" type="textarea" :rows="2" placeholder="抗渗、缓凝、早强等特殊要求" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="changeVisible" title="订单变更" width="520px" destroy-on-close>
      <el-form ref="changeFormRef" :model="changeForm" :rules="changeRules" label-width="96px">
        <el-form-item label="变更类型" prop="changeType">
          <el-radio-group v-model="changeForm.changeType">
            <el-radio value="QUANTITY">改量</el-radio>
            <el-radio value="TIME">改时间</el-radio>
            <el-radio value="CANCEL">取消订单</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="changeForm.changeType === 'QUANTITY'" label="新方量(m³)" prop="volume">
          <el-input-number v-model="changeForm.volume" :min="0.01" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item v-if="changeForm.changeType === 'TIME'" label="新浇筑时间" prop="pouringTime">
          <el-date-picker v-model="changeForm.pouringTime" type="datetime" style="width: 100%" />
        </el-form-item>
        <el-form-item label="变更原因" prop="reason">
          <el-input v-model="changeForm.reason" type="textarea" :rows="2" placeholder="请填写变更原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="changeVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitChange">提交变更</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="logsVisible" title="订单变更留痕" width="860px">
      <el-table :data="logs" border size="small">
        <el-table-column label="时间" width="165">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row }">{{ changeTypeLabel(row.changeType) }}</template>
        </el-table-column>
        <el-table-column prop="fieldName" label="字段" width="110" />
        <el-table-column prop="oldValue" label="变更前" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.oldValue ?? '-' }}</template>
        </el-table-column>
        <el-table-column prop="newValue" label="变更后" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.newValue ?? '-' }}</template>
        </el-table-column>
        <el-table-column prop="reason" label="原因" min-width="140">
          <template #default="{ row }">{{ row.reason || '-' }}</template>
        </el-table-column>
        <el-table-column prop="operatorName" label="操作人" width="110" />
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  changeOrder,
  completeOrder,
  confirmOrder,
  createOrder,
  fetchConstructionSiteOptions,
  fetchContracts,
  fetchCustomerOptions,
  fetchOrderChanges,
  fetchOrders,
  startOrder,
  updateOrder,
  voidOrder,
  type ConstructionSiteOption,
  type ContractItem,
  type CustomerOption,
  type OrderChangeLog,
  type OrderItem
} from '@/api/m1'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<OrderItem[]>([])
const total = ref(0)
const customerOptions = ref<CustomerOption[]>([])
const siteOptions = ref<ConstructionSiteOption[]>([])
const contractOptions = ref<ContractItem[]>([])
const timeRange = ref<[Date, Date] | null>(null)
const query = reactive({
  page: 1,
  size: 10,
  keyword: '',
  customerId: undefined as number | undefined,
  status: ''
})
const statusOptions = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已确认', value: 'CONFIRMED' },
  { label: '执行中', value: 'IN_PROGRESS' },
  { label: '已完成', value: 'COMPLETED' },
  { label: '已取消', value: 'CANCELLED' },
  { label: '已作废', value: 'VOIDED' }
]

function statusLabel(status: string): string {
  return statusOptions.find((s) => s.value === status)?.label || status
}

function statusTag(status: string): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'COMPLETED') return 'success'
  if (status === 'IN_PROGRESS') return 'primary'
  if (status === 'CONFIRMED') return 'warning'
  if (status === 'CANCELLED') return 'danger'
  if (status === 'VOIDED') return 'danger'
  return 'info'
}

function changeTypeLabel(type: string): string {
  const map: Record<string, string> = {
    QUANTITY: '改量',
    TIME: '改时间',
    CANCEL: '取消',
    VOID: '作废'
  }
  return map[type] || type
}

function canChange(status: string): boolean {
  return status === 'DRAFT' || status === 'CONFIRMED' || status === 'IN_PROGRESS'
}

function canVoid(status: string): boolean {
  return status !== 'COMPLETED' && status !== 'VOIDED'
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchOrders({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      customerId: query.customerId,
      status: query.status || undefined,
      startTime: timeRange.value ? timeRange.value[0].toISOString() : undefined,
      endTime: timeRange.value ? timeRange.value[1].toISOString() : undefined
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
  timeRange.value = null
  loadData(1)
}

async function loadCustomerRefs(customerId?: number) {
  siteOptions.value = []
  contractOptions.value = []
  if (!customerId) return
  const [sites, contracts] = await Promise.all([
    fetchConstructionSiteOptions(customerId),
    fetchContracts({ page: 1, size: 100, customerId, status: 'ACTIVE' })
  ])
  siteOptions.value = sites
  contractOptions.value = contracts.list
}

const submitting = ref(false)
const formVisible = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  orderNo: '',
  customerId: undefined as number | undefined,
  constructionSiteId: undefined as number | undefined,
  contractId: undefined as number | undefined,
  strengthGrade: '',
  volume: 50,
  pouringTime: null as Date | null,
  slump: '',
  pumpMethod: '',
  specialRequirements: '',
  remark: ''
})
const formRules: FormRules = {
  customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
  constructionSiteId: [{ required: true, message: '请选择工地', trigger: 'change' }],
  strengthGrade: [{ required: true, message: '请输入强度等级', trigger: 'blur' }],
  volume: [{ required: true, message: '请输入方量', trigger: 'blur' }],
  pouringTime: [{ required: true, message: '请选择浇筑时间', trigger: 'change' }]
}

async function onCustomerChange(customerId?: number) {
  form.constructionSiteId = undefined
  form.contractId = undefined
  await loadCustomerRefs(customerId)
}

function openCreate() {
  editingId.value = null
  form.orderNo = ''
  form.customerId = undefined
  form.constructionSiteId = undefined
  form.contractId = undefined
  form.strengthGrade = ''
  form.volume = 50
  form.pouringTime = null
  form.slump = ''
  form.pumpMethod = ''
  form.specialRequirements = ''
  form.remark = ''
  siteOptions.value = []
  contractOptions.value = []
  formVisible.value = true
}

async function openEdit(row: OrderItem) {
  editingId.value = row.id
  form.orderNo = row.orderNo
  form.customerId = row.customerId
  form.constructionSiteId = row.constructionSiteId
  form.contractId = row.contractId
  form.strengthGrade = row.strengthGrade
  form.volume = row.volume
  form.pouringTime = row.pouringTime ? new Date(row.pouringTime) : null
  form.slump = row.slump || ''
  form.pumpMethod = row.pumpMethod || ''
  form.specialRequirements = row.specialRequirements || ''
  form.remark = row.remark || ''
  await loadCustomerRefs(row.customerId)
  formVisible.value = true
}

async function submitForm() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid || !form.pouringTime) return
  submitting.value = true
  try {
    const payload = {
      orderNo: editingId.value ? undefined : form.orderNo || undefined,
      customerId: form.customerId,
      constructionSiteId: form.constructionSiteId,
      contractId: form.contractId,
      strengthGrade: form.strengthGrade.trim(),
      volume: form.volume,
      pouringTime: form.pouringTime.toISOString(),
      slump: form.slump || undefined,
      pumpMethod: form.pumpMethod || undefined,
      specialRequirements: form.specialRequirements || undefined,
      remark: form.remark || undefined
    }
    if (editingId.value) {
      await updateOrder(editingId.value, payload)
      ElMessage.success('保存成功')
    } else {
      await createOrder(payload)
      ElMessage.success('订单创建成功')
    }
    formVisible.value = false
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onTransition(row: OrderItem, action: 'confirm' | 'start' | 'complete') {
  const label = action === 'confirm' ? '确认' : action === 'start' ? '开始执行' : '完成'
  try {
    await ElMessageBox.confirm(`确认将订单「${row.orderNo}」${label}吗？`, '订单状态流转', { type: 'warning' })
    if (action === 'confirm') await confirmOrder(row.id)
    if (action === 'start') await startOrder(row.id)
    if (action === 'complete') await completeOrder(row.id)
    ElMessage.success(`已${label}`)
    await loadData()
  } catch {
    // 取消或失败
  }
}

const changeVisible = ref(false)
const changingOrderId = ref<number | null>(null)
const changeFormRef = ref<FormInstance>()
const changeForm = reactive({
  changeType: 'QUANTITY',
  volume: 0,
  pouringTime: null as Date | null,
  reason: ''
})
const changeRules: FormRules = {
  changeType: [{ required: true, message: '请选择变更类型', trigger: 'change' }],
  volume: [{ required: true, message: '请输入新方量', trigger: 'blur' }],
  pouringTime: [{ required: true, message: '请选择新浇筑时间', trigger: 'change' }]
}

function openChange(row: OrderItem) {
  changingOrderId.value = row.id
  changeForm.changeType = 'QUANTITY'
  changeForm.volume = row.volume
  changeForm.pouringTime = row.pouringTime ? new Date(row.pouringTime) : null
  changeForm.reason = ''
  changeVisible.value = true
}

async function submitChange() {
  if (!changeFormRef.value || !changingOrderId.value) return
  const valid = await changeFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await changeOrder(changingOrderId.value, {
      changeType: changeForm.changeType,
      volume: changeForm.changeType === 'QUANTITY' ? changeForm.volume : undefined,
      pouringTime: changeForm.changeType === 'TIME' && changeForm.pouringTime ? changeForm.pouringTime.toISOString() : undefined,
      reason: changeForm.reason || undefined
    })
    ElMessage.success('变更已提交')
    changeVisible.value = false
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onVoid(row: OrderItem) {
  try {
    const result = await ElMessageBox.prompt('请输入作废原因（可选）', `作废订单 ${row.orderNo}`, {
      inputPlaceholder: '作废原因',
      confirmButtonText: '确认作废',
      cancelButtonText: '取消'
    })
    await voidOrder(row.id, result.value || undefined)
    ElMessage.success('订单已作废')
    await loadData()
  } catch {
    // 取消或失败
  }
}

const logsVisible = ref(false)
const logs = ref<OrderChangeLog[]>([])

async function openLogs(row: OrderItem) {
  logs.value = await fetchOrderChanges(row.id)
  logsVisible.value = true
}

onMounted(async () => {
  await Promise.all([
    loadData(),
    fetchCustomerOptions().then((data) => (customerOptions.value = data)).catch(() => undefined)
  ])
})
</script>
