<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-select v-model="query.lineId" placeholder="全部产线" clearable style="width: 180px">
          <el-option v-for="l in lineOptions" :key="l.id" :label="`${l.name}（${l.code}）`" :value="l.id" />
        </el-select>
        <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="至"
          start-placeholder="班次开始日期" end-placeholder="班次结束日期" style="width: 280px" />
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m2:handover:create')" type="primary" :icon="Plus" @click="openCreate">提交交接班</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="shiftDate" label="班次日期" width="115" />
        <el-table-column prop="shiftName" label="班次" width="100" />
        <el-table-column prop="lineName" label="产线" min-width="130" />
        <el-table-column prop="handoverUserName" label="交接人" min-width="110" />
        <el-table-column prop="outputVolume" label="产量(m³)" width="110" />
        <el-table-column prop="outputTrucks" label="产量(车次)" width="105" />
        <el-table-column prop="unfinishedSummary" label="未完任务摘要" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">{{ row.unfinishedSummary || '-' }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="140">
          <template #default="{ row }">{{ row.remark || '-' }}</template>
        </el-table-column>
        <el-table-column label="提交时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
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

    <el-dialog v-model="dialogVisible" title="提交交接班记录" width="600px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="产线" prop="lineId">
          <el-select v-model="form.lineId" placeholder="请选择产线" style="width: 100%">
            <el-option v-for="l in lineOptions" :key="l.id" :label="`${l.name}（${l.code}）`" :value="l.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="班次日期" prop="shiftDate">
              <el-date-picker v-model="form.shiftDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="班次" prop="shiftName">
              <el-select v-model="form.shiftName" allow-create filterable default-first-option style="width: 100%">
                <el-option label="白班" value="白班" />
                <el-option label="夜班" value="夜班" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="产量(m³)" prop="outputVolume">
              <el-input-number v-model="form.outputVolume" :min="0" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="产量(车次)" prop="outputTrucks">
              <el-input-number v-model="form.outputTrucks" :min="0" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="交接人">
          <el-input :model-value="auth.me?.realName || auth.me?.username || ''" disabled />
        </el-form-item>
        <el-form-item label="未完任务摘要" prop="unfinishedSummary">
          <el-input v-model="form.unfinishedSummary" type="textarea" :rows="3" placeholder="未完成任务单、设备异常、待处理事项等" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { createHandover, fetchHandovers, fetchLineOptions, type HandoverItem, type LineOption } from '@/api/m2'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<HandoverItem[]>([])
const total = ref(0)
const lineOptions = ref<LineOption[]>([])
const dateRange = ref<[string, string] | null>(null)
const query = reactive({
  page: 1,
  size: 10,
  lineId: undefined as number | undefined
})

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchHandovers({
      page: query.page,
      size: query.size,
      lineId: query.lineId,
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
  query.lineId = undefined
  dateRange.value = null
  loadData(1)
}

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  lineId: undefined as number | undefined,
  shiftDate: '',
  shiftName: '白班',
  outputVolume: 0,
  outputTrucks: 0,
  unfinishedSummary: '',
  remark: ''
})
const rules: FormRules = {
  lineId: [{ required: true, message: '请选择产线', trigger: 'change' }],
  shiftDate: [{ required: true, message: '请选择班次日期', trigger: 'change' }],
  shiftName: [{ required: true, message: '请选择或输入班次', trigger: 'change' }]
}

function openCreate() {
  form.lineId = query.lineId
  form.shiftDate = ''
  form.shiftName = '白班'
  form.outputVolume = 0
  form.outputTrucks = 0
  form.unfinishedSummary = ''
  form.remark = ''
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await createHandover({
      lineId: form.lineId,
      shiftDate: form.shiftDate,
      shiftName: form.shiftName,
      outputVolume: form.outputVolume,
      outputTrucks: form.outputTrucks,
      unfinishedSummary: form.unfinishedSummary || undefined,
      remark: form.remark || undefined
    })
    ElMessage.success('交接班提交成功')
    dialogVisible.value = false
    await loadData(1)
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
