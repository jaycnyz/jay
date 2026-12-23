<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="试配编号 / 材料批次" clearable style="width: 190px" @keyup.enter="loadData(1)" />
        <el-select v-model="query.recipeId" placeholder="全部配方" clearable filterable style="width: 200px">
          <el-option v-for="r in recipeOptions" :key="r.id" :label="`${r.name}（${r.code}）`" :value="r.id" />
        </el-select>
        <el-select v-model="query.conclusion" placeholder="全部结论" clearable style="width: 120px">
          <el-option label="待录入" value="PENDING" />
          <el-option label="通过" value="PASS" />
          <el-option label="不通过" value="FAIL" />
        </el-select>
        <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="至"
          start-placeholder="试配开始日期" end-placeholder="试配结束日期" style="width: 260px" />
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m3:trial:create')" type="primary" :icon="Plus" @click="openCreate">新增试配申请</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="trialNo" label="试配编号" min-width="140" />
        <el-table-column label="配方" min-width="170">
          <template #default="{ row }">{{ row.recipeName || '-' }}（{{ row.recipeCode || '-' }}）</template>
        </el-table-column>
        <el-table-column label="版本" width="65">
          <template #default="{ row }">V{{ row.versionNo ?? '-' }}</template>
        </el-table-column>
        <el-table-column prop="strengthGrade" label="强度等级" width="85" />
        <el-table-column prop="trialDate" label="试配日期" width="110" />
        <el-table-column prop="materialBatches" label="材料批次" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.materialBatches || '-' }}</template>
        </el-table-column>
        <el-table-column prop="slump" label="坍落度" width="95">
          <template #default="{ row }">{{ row.slump || '-' }}</template>
        </el-table-column>
        <el-table-column prop="strength7d" label="7d(MPa)" width="90">
          <template #default="{ row }">{{ row.strength7d ?? '-' }}</template>
        </el-table-column>
        <el-table-column prop="strength28d" label="28d(MPa)" width="95">
          <template #default="{ row }">{{ row.strength28d ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="结论" width="90">
          <template #default="{ row }">
            <el-tag :type="conclusionTag(row.conclusion)" size="small">{{ conclusionLabel(row.conclusion) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button v-if="auth.hasPerm('m3:trial:conclusion') && row.conclusion === 'PENDING'" link type="primary" @click="openConclusion(row)">录入结论</el-button>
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

    <el-dialog v-model="createVisible" title="新增试配申请" width="600px" destroy-on-close>
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="96px">
        <el-form-item label="配方" prop="recipeId">
          <el-select v-model="createForm.recipeId" filterable placeholder="请选择配方" style="width: 100%" @change="onRecipeChange">
            <el-option v-for="r in recipeOptions" :key="r.id" :label="`${r.name}（${r.code}）· ${r.strengthGrade}`" :value="r.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="配方版本" prop="versionId">
          <el-select v-model="createForm.versionId" placeholder="请先选择配方" style="width: 100%">
            <el-option v-for="v in versionOptions" :key="v.id"
              :label="`V${v.versionNo} · ${versionLabel(v.status)}${v.changeNote ? ' · ' + v.changeNote : ''}`" :value="v.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="试配日期" prop="trialDate">
          <el-date-picker v-model="createForm.trialDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="材料批次" prop="materialBatches">
          <el-input v-model="createForm.materialBatches" type="textarea" :rows="2" placeholder="记录水泥、砂、石、外加剂等材料批次" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="createForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">提交申请</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="conclusionVisible" title="录入试配结论" width="600px" destroy-on-close>
      <el-alert v-if="currentTrial" type="info" :closable="false" class="rule-tip"
        :title="`${currentTrial.trialNo} · ${currentTrial.recipeName || ''} V${currentTrial.versionNo ?? ''} · 试配日期 ${currentTrial.trialDate}`" />
      <el-form ref="conclusionFormRef" :model="conclusionForm" :rules="conclusionRules" label-width="110px">
        <el-form-item label="坍落度" prop="slump">
          <el-input v-model="conclusionForm.slump" placeholder="如 180mm" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="7d 强度(MPa)" prop="strength7d">
              <el-input-number v-model="conclusionForm.strength7d" :min="0" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="28d 强度(MPa)" prop="strength28d">
              <el-input-number v-model="conclusionForm.strength28d" :min="0" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="试配结论" prop="conclusion">
          <el-radio-group v-model="conclusionForm.conclusion">
            <el-radio value="PASS">通过</el-radio>
            <el-radio value="FAIL">不通过</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="conclusionForm.remark" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="conclusionVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitConclusion">保存结论</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createTrial,
  fetchRecipeDetail,
  fetchRecipeOptions,
  fetchTrials,
  recordTrialConclusion,
  type RecipeOption,
  type RecipeVersion,
  type TrialItem
} from '@/api/m3'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<TrialItem[]>([])
const total = ref(0)
const recipeOptions = ref<RecipeOption[]>([])
const dateRange = ref<[string, string] | null>(null)
const query = reactive({
  page: 1,
  size: 10,
  keyword: '',
  recipeId: undefined as number | undefined,
  conclusion: ''
})

function conclusionLabel(conclusion: string): string {
  const map: Record<string, string> = { PENDING: '待录入', PASS: '通过', FAIL: '不通过' }
  return map[conclusion] || conclusion
}

function conclusionTag(conclusion: string): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (conclusion === 'PASS') return 'success'
  if (conclusion === 'FAIL') return 'danger'
  return 'info'
}

function versionLabel(status: string): string {
  const map: Record<string, string> = { DRAFT: '草稿', PENDING_REVIEW: '待审', EFFECTIVE: '生效', EXPIRED: '失效' }
  return map[status] || status
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchTrials({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      recipeId: query.recipeId,
      conclusion: query.conclusion || undefined,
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
  query.recipeId = undefined
  query.conclusion = ''
  dateRange.value = null
  loadData(1)
}

const submitting = ref(false)

// 新增申请
const createVisible = ref(false)
const createFormRef = ref<FormInstance>()
const versionOptions = ref<RecipeVersion[]>([])
const createForm = reactive({
  recipeId: undefined as number | undefined,
  versionId: undefined as number | undefined,
  trialDate: '',
  materialBatches: '',
  remark: ''
})
const createRules: FormRules = {
  recipeId: [{ required: true, message: '请选择配方', trigger: 'change' }],
  versionId: [{ required: true, message: '请选择配方版本', trigger: 'change' }],
  trialDate: [{ required: true, message: '请选择试配日期', trigger: 'change' }]
}

async function onRecipeChange(recipeId?: number) {
  createForm.versionId = undefined
  versionOptions.value = []
  if (!recipeId) return
  const detail = await fetchRecipeDetail(recipeId)
  versionOptions.value = detail.versions
  const effective = detail.versions.find((v) => v.status === 'EFFECTIVE')
  if (effective) createForm.versionId = effective.id
}

function openCreate() {
  createForm.recipeId = query.recipeId
  createForm.versionId = undefined
  createForm.trialDate = ''
  createForm.materialBatches = ''
  createForm.remark = ''
  versionOptions.value = []
  if (createForm.recipeId) {
    onRecipeChange(createForm.recipeId)
  }
  createVisible.value = true
}

async function submitCreate() {
  if (!createFormRef.value) return
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await createTrial({
      recipeId: createForm.recipeId,
      versionId: createForm.versionId,
      trialDate: createForm.trialDate,
      materialBatches: createForm.materialBatches || undefined,
      remark: createForm.remark || undefined
    })
    ElMessage.success('试配申请已创建')
    createVisible.value = false
    await loadData(1)
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// 结论
const conclusionVisible = ref(false)
const currentTrial = ref<TrialItem | null>(null)
const conclusionFormRef = ref<FormInstance>()
const conclusionForm = reactive({
  slump: '',
  strength7d: 0,
  strength28d: 0,
  conclusion: 'PASS',
  remark: ''
})
const conclusionRules: FormRules = {
  conclusion: [{ required: true, message: '请选择试配结论', trigger: 'change' }]
}

function openConclusion(row: TrialItem) {
  currentTrial.value = row
  conclusionForm.slump = ''
  conclusionForm.strength7d = 0
  conclusionForm.strength28d = 0
  conclusionForm.conclusion = 'PASS'
  conclusionForm.remark = ''
  conclusionVisible.value = true
}

async function submitConclusion() {
  if (!conclusionFormRef.value || !currentTrial.value) return
  const valid = await conclusionFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await recordTrialConclusion(currentTrial.value.id, {
      slump: conclusionForm.slump || undefined,
      strength7d: conclusionForm.strength7d,
      strength28d: conclusionForm.strength28d,
      conclusion: conclusionForm.conclusion,
      remark: conclusionForm.remark || undefined
    })
    ElMessage.success('试配结论已保存')
    conclusionVisible.value = false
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
    fetchRecipeOptions().then((data) => (recipeOptions.value = data)).catch(() => undefined)
  ])
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 12px;
}
</style>
