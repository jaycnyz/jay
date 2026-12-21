<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="排产开始日期"
          end-placeholder="排产结束日期"
          style="width: 280px"
        />
        <el-select v-model="lineId" placeholder="全部产线" clearable style="width: 180px">
          <el-option v-for="l in lineOptions" :key="l.id" :label="`${l.name}（${l.code}）`" :value="l.id" />
        </el-select>
        <el-button type="primary" :loading="loading" @click="loadData">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m2:schedule:generate')" type="primary" :icon="Plus" @click="openDraft">从已确认订单生成排产草稿</el-button>
        <el-button @click="router.push('/m2/tasks')">任务单管理</el-button>
      </div>

      <el-alert type="info" :closable="false" class="rule-tip"
        title="排产草稿生成规则：按所选开始时间与单任务时长顺序排布（非自动优化算法），可后续在任务单页人工调整/插单；产能校验按产线日产能与重叠时段产能进行，BLOCK 阻止、WARN 提示允许。" />

      <div class="section-title">产线产能使用情况</div>
      <el-table v-loading="loading" :data="capacityRows" border size="small" class="section-table">
        <el-table-column prop="planDate" label="排产日期" width="110" />
        <el-table-column prop="lineName" label="产线" min-width="130" />
        <el-table-column label="日产能使用" min-width="190">
          <template #default="{ row }">
            <span>{{ row.usedCapacity }} / {{ row.dailyCapacity }} {{ unitLabel(row.capacityUnit) }}</span>
            <el-tag v-if="row.over" type="danger" size="small" class="over-tag">超产能</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时段产能使用" min-width="320">
          <template #default="{ row }">
            <span v-if="!row.slots || row.slots.length === 0">未配置时段（按日产能校验）</span>
            <el-tag v-for="(s, idx) in row.slots" :key="idx" :type="s.over ? 'danger' : 'info'" size="small" class="slot-tag">
              {{ s.startTime }}-{{ s.endTime }}：{{ s.usedCapacity }}/{{ s.capacity }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>

      <div class="section-title">工地时段冲突提示</div>
      <el-empty v-if="conflicts.length === 0" description="当前日期范围内无工地时段冲突" :image-size="60" />
      <el-table v-else :data="conflicts" border size="small" class="section-table">
        <el-table-column label="冲突类型" width="140">
          <template #default="{ row }">
            <el-tag :type="row.type === 'SITE_OVERLAP' ? 'danger' : 'warning'" size="small">
              {{ row.type === 'SITE_OVERLAP' ? '工地时段重叠' : '浇筑时间冲突' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="taskNo" label="任务单" min-width="140" />
        <el-table-column prop="relatedTaskNo" label="关联任务单" min-width="140">
          <template #default="{ row }">{{ row.relatedTaskNo || '-' }}</template>
        </el-table-column>
        <el-table-column prop="constructionSiteName" label="工地" min-width="120">
          <template #default="{ row }">{{ row.constructionSiteName || '-' }}</template>
        </el-table-column>
        <el-table-column label="排产时段" min-width="200">
          <template #default="{ row }">{{ formatTime(row.plannedStart) }} ~ {{ formatTime(row.plannedEnd) }}</template>
        </el-table-column>
        <el-table-column label="要求浇筑时间" min-width="160">
          <template #default="{ row }">{{ formatTime(row.requiredPouringTime) }}</template>
        </el-table-column>
        <el-table-column prop="message" label="提示" min-width="220" show-overflow-tooltip />
      </el-table>

      <div class="section-title">排产任务预览（最多 100 条）</div>
      <el-table :data="tasks" border size="small" class="section-table">
        <el-table-column prop="taskNo" label="任务单号" min-width="140" />
        <el-table-column prop="orderNo" label="订单号" min-width="140" />
        <el-table-column prop="customerName" label="客户" min-width="110" />
        <el-table-column prop="constructionSiteName" label="工地" min-width="110" />
        <el-table-column prop="lineName" label="产线" min-width="110" />
        <el-table-column prop="strengthGrade" label="强度" width="80" />
        <el-table-column prop="volume" label="方量(m³)" width="90" />
        <el-table-column label="车次" width="90">
          <template #default="{ row }">{{ row.truckCount }} 车</template>
        </el-table-column>
        <el-table-column label="计划时段" min-width="190">
          <template #default="{ row }">{{ formatTime(row.plannedStart) }} ~ {{ formatTime(row.plannedEnd) }}</template>
        </el-table-column>
        <el-table-column prop="priority" label="优先级" width="75" />
        <el-table-column label="插单" width="70">
          <template #default="{ row }">
            <el-tag v-if="row.isInserted" type="danger" size="small">插单</el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="draftVisible" title="从已确认订单生成排产草稿" width="680px" destroy-on-close>
      <el-form ref="draftFormRef" :model="draftForm" :rules="draftRules" label-width="100px">
        <el-form-item label="产线" prop="lineId">
          <el-select v-model="draftForm.lineId" placeholder="请选择产线" style="width: 100%">
            <el-option v-for="l in lineOptions" :key="l.id" :label="`${l.name}（${l.code}）`" :value="l.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="排产日期" prop="planDate">
              <el-date-picker v-model="draftForm.planDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开始时间" prop="startTime">
              <el-time-picker v-model="draftForm.startTime" format="HH:mm" value-format="HH:mm" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="单任务时长" prop="durationMinutes">
              <el-input-number v-model="draftForm.durationMinutes" :min="15" :max="720" :step="15" style="width: 100%" />
              <span class="form-tip">分钟</span>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="优先级" prop="priority">
              <el-input-number v-model="draftForm.priority" :min="1" :max="9" style="width: 100%" />
              <span class="form-tip">1 最高，默认 5</span>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="已确认订单" prop="orderIds">
          <el-select v-model="draftForm.orderIds" multiple filterable placeholder="请选择已确认订单" style="width: 100%">
            <el-option
              v-for="o in confirmedOrders"
              :key="o.id"
              :label="`${o.orderNo} · ${o.customerName || ''} / ${o.constructionSiteName || ''} · ${o.strengthGrade} · ${o.volume}m³`"
              :value="o.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="draftVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitDraft">生成草稿</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { fetchCapacity, fetchConflicts, fetchLineOptions, fetchTasks, generateDrafts, type CapacityRow, type ConflictItem, type LineOption, type TaskItem } from '@/api/m2'
import { fetchOrders, type OrderItem } from '@/api/m1'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const router = useRouter()
const loading = ref(false)
const lineOptions = ref<LineOption[]>([])
const capacityRows = ref<CapacityRow[]>([])
const conflicts = ref<ConflictItem[]>([])
const tasks = ref<TaskItem[]>([])
const lineId = ref<number | undefined>(undefined)
const dateRange = ref<[string, string] | null>(defaultRange())

function pad(n: number): string {
  return String(n).padStart(2, '0')
}

function formatDate(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function defaultRange(): [string, string] {
  const today = new Date()
  const end = new Date(today)
  end.setDate(end.getDate() + 6)
  return [formatDate(today), formatDate(end)]
}

function unitLabel(unit: string): string {
  return unit === 'TRUCK' ? '车次' : 'm³'
}

function statusLabel(status: string): string {
  const map: Record<string, string> = {
    DRAFT: '草稿',
    DISPATCHED: '已下发',
    IN_PRODUCTION: '生产中',
    COMPLETED: '已完成',
    CANCELLED: '已取消'
  }
  return map[status] || status
}

function statusTag(status: string): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'COMPLETED') return 'success'
  if (status === 'IN_PRODUCTION') return 'primary'
  if (status === 'DISPATCHED') return 'warning'
  if (status === 'CANCELLED') return 'danger'
  return 'info'
}

async function loadData() {
  loading.value = true
  try {
    const params: Record<string, unknown> = {}
    if (dateRange.value) {
      params.startDate = dateRange.value[0]
      params.endDate = dateRange.value[1]
    }
    if (lineId.value) params.lineId = lineId.value
    const [capacity, conflictData, taskPage] = await Promise.all([
      fetchCapacity(params),
      fetchConflicts({ startDate: params.startDate, endDate: params.endDate }),
      fetchTasks({ ...params, page: 1, size: 100 })
    ])
    capacityRows.value = capacity
    conflicts.value = conflictData
    tasks.value = taskPage.list
  } finally {
    loading.value = false
  }
}

function reset() {
  dateRange.value = defaultRange()
  lineId.value = undefined
  loadData()
}

const draftVisible = ref(false)
const submitting = ref(false)
const draftFormRef = ref<FormInstance>()
const confirmedOrders = ref<OrderItem[]>([])
const draftForm = reactive({
  lineId: undefined as number | undefined,
  planDate: formatDate(new Date()),
  startTime: '08:00',
  durationMinutes: 120,
  priority: 5,
  orderIds: [] as number[]
})
const draftRules: FormRules = {
  lineId: [{ required: true, message: '请选择产线', trigger: 'change' }],
  planDate: [{ required: true, message: '请选择排产日期', trigger: 'change' }],
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  orderIds: [{ required: true, message: '请选择已确认订单', trigger: 'change' }]
}

async function openDraft() {
  draftForm.lineId = lineId.value
  draftForm.planDate = dateRange.value ? dateRange.value[0] : formatDate(new Date())
  draftForm.startTime = '08:00'
  draftForm.durationMinutes = 120
  draftForm.priority = 5
  draftForm.orderIds = []
  const result = await fetchOrders({ page: 1, size: 100, status: 'CONFIRMED' })
  confirmedOrders.value = result.list
  draftVisible.value = true
}

async function submitDraft() {
  if (!draftFormRef.value) return
  const valid = await draftFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const result = await generateDrafts({
      orderIds: draftForm.orderIds,
      lineId: draftForm.lineId,
      planDate: draftForm.planDate,
      startTime: draftForm.startTime,
      durationMinutes: draftForm.durationMinutes,
      priority: draftForm.priority
    })
    draftVisible.value = false
    ElMessage.success(`已生成 ${result.tasks.length} 张排产草稿任务单`)
    if (result.warnings && result.warnings.length > 0) {
      await ElMessageBox.alert(result.warnings.join('\n'), '产能提示（WARN 策略已允许保存）', { confirmButtonText: '知道了' })
    }
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await Promise.all([
    loadData(),
    fetchLineOptions().then((data) => (lineOptions.value = data)).catch(() => undefined)
  ])
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 14px;
}

.section-title {
  margin: 18px 0 10px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}

.section-table {
  margin-bottom: 8px;
}

.over-tag {
  margin-left: 8px;
}

.slot-tag {
  margin-right: 6px;
  margin-bottom: 2px;
}
</style>
