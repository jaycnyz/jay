<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <el-alert type="info" :closable="false" class="rule-tip"
        title="盘点按已入库批次进行：差异 = 实盘数量 - 账面数量，自动生成盘盈/盘亏流水并更新批次库存；盘点操作进入操作审计。" />
      <div class="toolbar">
        <el-select v-model="query.materialId" filterable clearable placeholder="全部材料" style="width: 190px">
          <el-option v-for="m in materialOptions" :key="m.id" :label="m.materialName" :value="m.id" />
        </el-select>
        <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="至"
          start-placeholder="盘点开始日期" end-placeholder="盘点结束日期" style="width: 260px" />
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m4:stocktake:create')" type="primary" :icon="Plus" @click="openCreate">新增盘点</el-button>
      </div>
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="stocktakeNo" label="盘点单号" min-width="145" />
        <el-table-column prop="batchNo" label="批次号" min-width="145" />
        <el-table-column prop="materialName" label="材料" min-width="110" />
        <el-table-column prop="bookQuantity" label="账面数量" width="105" />
        <el-table-column prop="countedQuantity" label="实盘数量" width="105" />
        <el-table-column label="差异" width="100">
          <template #default="{ row }">{{ row.diffQuantity }} {{ row.unit || '' }}</template>
        </el-table-column>
        <el-table-column label="盘点结果" width="95">
          <template #default="{ row }">
            <el-tag :type="resultTag(row.result)" size="small">{{ resultLabel(row.result) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="stocktakeDate" label="盘点日期" width="110" />
        <el-table-column prop="remark" label="备注" min-width="140">
          <template #default="{ row }">{{ row.remark || '-' }}</template>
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

    <el-dialog v-model="dialogVisible" title="新增盘点" width="560px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="入库批次" prop="batchId">
          <el-select v-model="form.batchId" filterable placeholder="请选择已入库批次" style="width: 100%" @change="onBatchChange">
            <el-option v-for="b in inStockBatches" :key="b.id"
              :label="`${b.batchNo} · ${b.materialName || ''} · 库存 ${b.stockQuantity ?? 0} ${b.materialUnit || ''}`" :value="b.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="selectedBatch" label="账面数量">
          <span>{{ selectedBatch.stockQuantity ?? 0 }} {{ selectedBatch.materialUnit || '' }}</span>
        </el-form-item>
        <el-form-item label="实盘数量" prop="countedQuantity">
          <el-input-number v-model="form.countedQuantity" :min="0" :precision="3" style="width: 100%" />
        </el-form-item>
        <el-form-item label="盘点日期" prop="stocktakeDate">
          <el-date-picker v-model="form.stocktakeDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">确认盘点</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { createStocktake, fetchBatches, fetchMaterialOptions, fetchStocktakes, type BatchItem, type MaterialOption, type StocktakeItem } from '@/api/m4'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<StocktakeItem[]>([])
const total = ref(0)
const materialOptions = ref<MaterialOption[]>([])
const dateRange = ref<[string, string] | null>(null)
const query = reactive({ page: 1, size: 10, materialId: undefined as number | undefined })

function resultLabel(result: string): string {
  if (result === 'MATCH') return '账实相符'
  if (result === 'LOSS') return '盘亏'
  if (result === 'GAIN') return '盘盈'
  return result
}
function resultTag(result: string): 'success' | 'danger' | 'warning' | 'info' {
  if (result === 'MATCH') return 'success'
  if (result === 'LOSS') return 'danger'
  if (result === 'GAIN') return 'warning'
  return 'info'
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchStocktakes({
      page: query.page,
      size: query.size,
      materialId: query.materialId,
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
  query.materialId = undefined
  dateRange.value = null
  loadData(1)
}

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const inStockBatches = ref<BatchItem[]>([])
const form = reactive({
  batchId: undefined as number | undefined,
  countedQuantity: 0,
  stocktakeDate: '',
  remark: ''
})
const rules: FormRules = {
  batchId: [{ required: true, message: '请选择批次', trigger: 'change' }],
  countedQuantity: [{ required: true, message: '请输入实盘数量', trigger: 'blur' }],
  stocktakeDate: [{ required: true, message: '请选择盘点日期', trigger: 'change' }]
}
const selectedBatch = computed(() => inStockBatches.value.find((b) => b.id === form.batchId))

function todayString(): string {
  const now = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

function onBatchChange() {
  const batch = selectedBatch.value
  if (batch) {
    form.countedQuantity = batch.stockQuantity ?? 0
  }
}

async function openCreate() {
  form.batchId = undefined
  form.countedQuantity = 0
  form.stocktakeDate = todayString()
  form.remark = ''
  try {
    const result = await fetchBatches({ page: 1, size: 100, status: 'IN_STOCK' })
    inStockBatches.value = result.list
  } catch {
    inStockBatches.value = []
  }
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const result = await createStocktake({
      batchId: form.batchId as number,
      countedQuantity: form.countedQuantity,
      stocktakeDate: form.stocktakeDate,
      remark: form.remark || undefined
    })
    dialogVisible.value = false
    if (result.result !== 'MATCH') {
      await ElMessageBox.alert(
        `盘点结果：${resultLabel(result.result)}，差异 ${result.diffQuantity} ${result.unit || ''}（已自动生成${result.result === 'LOSS' ? '盘亏' : '盘盈'}流水并更新库存）。`,
        '盘点完成',
        { confirmButtonText: '知道了' }
      )
    } else {
      ElMessage.success('盘点完成，账实相符')
    }
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  materialOptions.value = await fetchMaterialOptions().catch(() => [])
  await loadData()
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 14px;
}
</style>
