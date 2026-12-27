<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="任务单号 / 强度等级" clearable style="width: 190px" @keyup.enter="loadData(1)" />
        <el-select v-model="query.lineId" placeholder="全部产线" clearable style="width: 160px">
          <el-option v-for="l in lineOptions" :key="l.id" :label="`${l.name}（${l.code}）`" :value="l.id" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
          <el-option v-for="s in statusOptions" :key="s.value" :label="s.label" :value="s.value" />
        </el-select>
        <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="至"
          start-placeholder="排产开始日期" end-placeholder="排产结束日期" style="width: 260px" />
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m2:task:create')" type="primary" :icon="Plus" @click="openCreate(false)">新增任务单</el-button>
        <el-button v-if="auth.hasPerm('m2:task:create')" type="danger" plain :icon="Plus" @click="openCreate(true)">插单</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="taskNo" label="任务单号" min-width="145" />
        <el-table-column prop="orderNo" label="订单号" min-width="140">
          <template #default="{ row }">{{ row.orderNo || '-' }}</template>
        </el-table-column>
        <el-table-column prop="customerName" label="客户" min-width="110" />
        <el-table-column prop="constructionSiteName" label="工地" min-width="110" />
        <el-table-column prop="lineName" label="产线" min-width="110" />
        <el-table-column prop="strengthGrade" label="强度" width="75" />
        <el-table-column prop="volume" label="方量(m³)" width="90" />
        <el-table-column label="车次" width="115">
          <template #default="{ row }">{{ row.truckCount }} 车 × {{ row.truckVolume }}m³</template>
        </el-table-column>
        <el-table-column label="计划时段" min-width="190">
          <template #default="{ row }">{{ formatTime(row.plannedStart) }} ~ {{ formatTime(row.plannedEnd) }}</template>
        </el-table-column>
        <el-table-column label="优先级" width="75">
          <template #default="{ row }">
            <el-tag :type="row.priority <= 3 ? 'danger' : 'info'" size="small">{{ row.priority }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="插单" width="70">
          <template #default="{ row }">
            <el-tag v-if="row.isInserted" type="danger" size="small">插单</el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column label="配方版本" min-width="130">
          <template #default="{ row }">{{ recipeVersionLabel(row) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="320" fixed="right">
          <template #default="{ row }">
            <el-button v-if="auth.hasPerm('m2:task:adjust') && (row.status === 'DRAFT' || row.status === 'DISPATCHED')" link type="primary" @click="openEdit(row)">调整</el-button>
            <el-button v-if="auth.hasPerm('m2:task:status') && row.status === 'DRAFT'" link type="success" @click="onTransition(row, 'dispatch')">下发</el-button>
            <el-button v-if="auth.hasPerm('m2:task:status') && row.status === 'DISPATCHED'" link type="success" @click="onTransition(row, 'start')">开始生产</el-button>
            <el-button v-if="auth.hasPerm('m2:task:status') && row.status === 'IN_PRODUCTION'" link type="success" @click="onTransition(row, 'complete')">完成</el-button>
            <el-button v-if="auth.hasPerm('m2:task:adjust') && row.status !== 'COMPLETED' && row.status !== 'CANCELLED'" link type="danger" @click="onCancel(row)">取消</el-button>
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

    <el-dialog v-model="formVisible" :title="dialogTitle" width="680px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="105px">
        <el-form-item label="订单" prop="orderId">
          <el-select v-model="form.orderId" :disabled="!!editingId" filterable placeholder="请选择已确认/执行中订单" style="width: 100%" @change="onOrderChange">
            <el-option v-for="o in orderOptions" :key="o.id"
              :label="`${o.orderNo} · ${o.customerName || ''} / ${o.constructionSiteName || ''} · ${o.strengthGrade} · ${o.volume}m³`"
              :value="o.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="产线" prop="lineId">
              <el-select v-model="form.lineId" placeholder="请选择产线" style="width: 100%" @change="onLineChange">
                <el-option v-for="l in lineOptions" :key="l.id" :label="`${l.name}（${l.code}）`" :value="l.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排产日期" prop="planDate">
              <el-date-picker v-model="form.planDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="计划开始" prop="startTime">
              <el-time-picker v-model="form.startTime" format="HH:mm" value-format="HH:mm" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="计划结束" prop="endTime">
              <el-time-picker v-model="form.endTime" format="HH:mm" value-format="HH:mm" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="方量(m³)" prop="volume">
              <el-input-number v-model="form.volume" :min="0.01" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="单车方量" prop="truckVolume">
              <el-input-number v-model="form.truckVolume" :min="0.01" :precision="2" style="width: 100%" />
              <span class="form-tip">预计 {{ previewTruckCount }} 车</span>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="优先级" prop="priority">
              <el-input-number v-model="form.priority" :min="1" :max="9" style="width: 100%" />
              <span class="form-tip">1 最高，默认 5</span>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="是否插单" prop="isInserted">
              <el-switch v-model="form.isInserted" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="配方版本" prop="recipeVersionId">
          <el-select v-model="form.recipeVersionId" filterable clearable placeholder="可选，留空则 M4 不执行倒冲" style="width: 100%">
            <el-option v-for="v in formRecipeVersionOptions" :key="v.versionId"
              :label="`${v.recipeName}（${v.recipeCode}）· V${v.versionNo} · ${v.strengthGrade}${v.status === 'EFFECTIVE' ? '' : ' · ' + versionStatusLabel(v.status)}`"
              :value="v.versionId" />
          </el-select>
          <span class="form-tip">新绑定仅可选择 M3 生效版本；已绑定版本后续失效不影响继续调整与倒冲</span>
        </el-form-item>
        <el-form-item label="配合比说明" prop="recipeVersionPlaceholder">
          <el-input v-model="form.recipeVersionPlaceholder" placeholder="可选，补充说明" />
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
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  cancelTask,
  completeTask,
  createTask,
  dispatchTask,
  fetchLineOptions,
  fetchTasks,
  startTask,
  updateTask,
  type LineOption,
  type TaskItem
} from '@/api/m2'
import { fetchOrders, type OrderItem } from '@/api/m1'
import { fetchRecipeVersionOptions, type RecipeVersionOption } from '@/api/m3'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<TaskItem[]>([])
const total = ref(0)
const lineOptions = ref<LineOption[]>([])
const orderOptions = ref<OrderItem[]>([])
const recipeVersionOptions = ref<RecipeVersionOption[]>([])
const originalRecipeVersionId = ref<number | undefined>(undefined)
const dateRange = ref<[string, string] | null>(null)
const query = reactive({
  page: 1,
  size: 10,
  keyword: '',
  lineId: undefined as number | undefined,
  status: ''
})
const statusOptions = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已下发', value: 'DISPATCHED' },
  { label: '生产中', value: 'IN_PRODUCTION' },
  { label: '已完成', value: 'COMPLETED' },
  { label: '已取消', value: 'CANCELLED' }
]

function statusLabel(status: string): string {
  return statusOptions.find((s) => s.value === status)?.label || status
}

function statusTag(status: string): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'COMPLETED') return 'success'
  if (status === 'IN_PRODUCTION') return 'primary'
  if (status === 'DISPATCHED') return 'warning'
  if (status === 'CANCELLED') return 'danger'
  return 'info'
}

function shanghaiParts(iso?: string): { date: string; time: string } {
  if (!iso) return { date: '', time: '' }
  const shifted = new Date(new Date(iso).getTime() + 8 * 3600 * 1000).toISOString()
  return { date: shifted.slice(0, 10), time: shifted.slice(11, 16) }
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchTasks({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      lineId: query.lineId,
      status: query.status || undefined,
      startDate: dateRange.value ? dateRange.value[0] : undefined,
      endDate: dateRange.value ? dateRange.value[1] : undefined
    })
    rows.value = result.list
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.lineId = undefined
  query.status = ''
  dateRange.value = null
  loadData(1)
}

async function loadOrderOptions() {
  const [confirmed, inProgress] = await Promise.all([
    fetchOrders({ page: 1, size: 100, status: 'CONFIRMED' }),
    fetchOrders({ page: 1, size: 100, status: 'IN_PROGRESS' })
  ])
  const map = new Map<number, OrderItem>()
  confirmed.list.forEach((o) => map.set(o.id, o))
  inProgress.list.forEach((o) => map.set(o.id, o))
  orderOptions.value = [...map.values()]
}

const submitting = ref(false)
const formVisible = ref(false)
const editingId = ref<number | null>(null)
const inserting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  orderId: undefined as number | undefined,
  lineId: undefined as number | undefined,
  planDate: '',
  startTime: '08:00',
  endTime: '10:00',
  volume: 0,
  truckVolume: 8,
  priority: 5,
  isInserted: false,
  recipeVersionId: undefined as number | undefined,
  recipeVersionPlaceholder: '',
  remark: ''
})
const rules: FormRules = {
  orderId: [{ required: true, message: '请选择订单', trigger: 'change' }],
  lineId: [{ required: true, message: '请选择产线', trigger: 'change' }],
  planDate: [{ required: true, message: '请选择排产日期', trigger: 'change' }],
  startTime: [{ required: true, message: '请选择计划开始时间', trigger: 'change' }],
  endTime: [{ required: true, message: '请选择计划结束时间', trigger: 'change' }],
  volume: [{ required: true, message: '请输入方量', trigger: 'blur' }],
  truckVolume: [{ required: true, message: '请输入单车方量', trigger: 'blur' }]
}

const dialogTitle = computed(() => {
  if (editingId.value) return '调整任务单'
  return inserting.value ? '插单（新增任务单）' : '新增任务单'
})

const previewTruckCount = computed(() => {
  if (!form.volume || !form.truckVolume) return 0
  return Math.ceil(form.volume / form.truckVolume)
})

function onOrderChange(orderId?: number) {
  const order = orderOptions.value.find((o) => o.id === orderId)
  if (order) {
    form.volume = order.volume
  }
}

function onLineChange(lineId?: number) {
  const line = lineOptions.value.find((l) => l.id === lineId)
  if (line) {
    form.truckVolume = line.truckVolume
  }
}

function resetForm() {
  form.orderId = undefined
  form.lineId = undefined
  form.planDate = ''
  form.startTime = '08:00'
  form.endTime = '10:00'
  form.volume = 0
  form.truckVolume = 8
  form.priority = 5
  form.isInserted = false
  form.recipeVersionId = undefined
  form.recipeVersionPlaceholder = ''
  form.remark = ''
}

function versionStatusLabel(status: string): string {
  if (status === 'EFFECTIVE') return '生效中'
  if (status === 'EXPIRED') return '已失效'
  if (status === 'PENDING_REVIEW') return '待审'
  if (status === 'DRAFT') return '草稿'
  return status
}

function recipeVersionLabel(row: TaskItem): string {
  if (row.recipeVersionId) {
    const option = recipeVersionOptions.value.find((v) => v.versionId === row.recipeVersionId)
    if (option) {
      const suffix = option.status === 'EFFECTIVE' ? '' : `（${versionStatusLabel(option.status)}）`
      return `${option.recipeName}（${option.recipeCode}）· V${option.versionNo}${suffix}`
    }
    return `版本 #${row.recipeVersionId}`
  }
  return row.recipeVersionPlaceholder || '-'
}

// 新绑定仅允许生效版本；编辑时保留当前已绑定版本（含后续失效的存量绑定）以便展示与不修改保存
const formRecipeVersionOptions = computed(() =>
  recipeVersionOptions.value.filter(
    (v) => v.status === 'EFFECTIVE' || v.versionId === originalRecipeVersionId.value
  )
)

async function loadRecipeVersionOptions() {
  try {
    recipeVersionOptions.value = await fetchRecipeVersionOptions()
  } catch {
    recipeVersionOptions.value = []
  }
}

async function openCreate(insert: boolean) {
  editingId.value = null
  inserting.value = insert
  originalRecipeVersionId.value = undefined
  resetForm()
  form.isInserted = insert
  form.priority = insert ? 1 : 5
  if (query.lineId) {
    form.lineId = query.lineId
    onLineChange(form.lineId)
  }
  if (dateRange.value) form.planDate = dateRange.value[0]
  await loadOrderOptions()
  formVisible.value = true
}

async function openEdit(row: TaskItem) {
  editingId.value = row.id
  inserting.value = false
  resetForm()
  await loadOrderOptions()
  if (!orderOptions.value.some((o) => o.id === row.orderId)) {
    orderOptions.value.unshift({
      id: row.orderId,
      orderNo: row.orderNo || `#${row.orderId}`,
      customerName: row.customerName,
      constructionSiteId: row.constructionSiteId,
      constructionSiteName: row.constructionSiteName,
      strengthGrade: row.strengthGrade,
      volume: row.volume,
      pouringTime: row.pouringTime || '',
      status: ''
    } as OrderItem)
  }
  const start = shanghaiParts(row.plannedStart)
  const end = shanghaiParts(row.plannedEnd)
  form.orderId = row.orderId
  form.lineId = row.lineId
  form.planDate = start.date
  form.startTime = start.time
  form.endTime = end.time
  form.volume = row.volume
  form.truckVolume = row.truckVolume
  form.priority = row.priority
  form.isInserted = row.isInserted
  originalRecipeVersionId.value = row.recipeVersionId
  form.recipeVersionId = row.recipeVersionId
  form.recipeVersionPlaceholder = row.recipeVersionPlaceholder || ''
  form.remark = row.remark || ''
  formVisible.value = true
}

async function submitForm() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    if (editingId.value) {
      const updated = await updateTask(editingId.value, {
        lineId: form.lineId,
        planDate: form.planDate,
        startTime: form.startTime,
        endTime: form.endTime,
        volume: form.volume,
        priority: form.priority,
        isInserted: form.isInserted,
        truckVolume: form.truckVolume,
        recipeVersionId: form.recipeVersionId,
        recipeVersionPlaceholder: form.recipeVersionPlaceholder || undefined,
        remark: form.remark || undefined
      })
      ElMessage.success('保存成功')
      if (updated.capacityWarnings && updated.capacityWarnings.length > 0) {
        await ElMessageBox.alert(updated.capacityWarnings.join('\n'), '产能提示', { confirmButtonText: '知道了' })
      }
    } else {
      const created = await createTask({
        orderId: form.orderId,
        lineId: form.lineId,
        planDate: form.planDate,
        startTime: form.startTime,
        endTime: form.endTime,
        volume: form.volume,
        priority: form.priority,
        isInserted: form.isInserted,
        truckVolume: form.truckVolume,
        recipeVersionId: form.recipeVersionId,
        recipeVersionPlaceholder: form.recipeVersionPlaceholder || undefined,
        remark: form.remark || undefined
      })
      ElMessage.success(form.isInserted ? '插单成功' : '任务单创建成功')
      if (created.capacityWarnings && created.capacityWarnings.length > 0) {
        await ElMessageBox.alert(created.capacityWarnings.join('\n'), '产能提示（WARN 策略已允许保存）', { confirmButtonText: '知道了' })
      }
    }
    formVisible.value = false
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onTransition(row: TaskItem, action: 'dispatch' | 'start' | 'complete') {
  const label = action === 'dispatch' ? '下发' : action === 'start' ? '开始生产' : '完成'
  try {
    await ElMessageBox.confirm(`确认将任务单「${row.taskNo}」${label}吗？`, '任务单状态流转', { type: 'warning' })
    if (action === 'dispatch') await dispatchTask(row.id)
    if (action === 'start') await startTask(row.id)
    if (action === 'complete') await completeTask(row.id)
    ElMessage.success(`已${label}`)
    await loadData()
  } catch {
    // 取消或失败
  }
}

async function onCancel(row: TaskItem) {
  try {
    const result = await ElMessageBox.prompt('请输入取消原因（可选）', `取消任务单 ${row.taskNo}`, {
      inputPlaceholder: '取消原因',
      confirmButtonText: '确认取消',
      cancelButtonText: '返回'
    })
    await cancelTask(row.id, result.value || undefined)
    ElMessage.success('任务单已取消')
    await loadData()
  } catch {
    // 取消或失败
  }
}

onMounted(async () => {
  await Promise.all([
    loadData(),
    fetchLineOptions().then((data) => (lineOptions.value = data)).catch(() => undefined),
    loadRecipeVersionOptions()
  ])
})
</script>
