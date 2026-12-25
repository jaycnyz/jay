<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <el-alert type="info" :closable="false" class="rule-tip"
        title="检验不合格批次（REJECTED）退货不扣库存；已入库批次（IN_STOCK）退货按批次库存扣减并生成退货流水；待入库批次不可退货。完整不合格评审留 M6，退货操作进入操作审计。" />
      <div class="toolbar">
        <el-select v-model="query.materialId" filterable clearable placeholder="全部材料" style="width: 190px">
          <el-option v-for="m in materialOptions" :key="m.id" :label="m.materialName" :value="m.id" />
        </el-select>
        <el-select v-model="query.supplierId" filterable clearable placeholder="全部供应商" style="width: 190px">
          <el-option v-for="s in supplierOptions" :key="s.id" :label="`${s.name}（${s.code}）`" :value="s.id" />
        </el-select>
        <el-date-picker v-model="timeRange" type="datetimerange" range-separator="至"
          start-placeholder="退货开始时间" end-placeholder="退货结束时间" style="width: 340px" />
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m4:return:create')" type="primary" :icon="Plus" @click="openCreate">新增退货</el-button>
      </div>
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="returnNo" label="退货单号" min-width="145" />
        <el-table-column prop="batchNo" label="批次号" min-width="145" />
        <el-table-column prop="materialName" label="材料" min-width="110" />
        <el-table-column prop="supplierName" label="供应商" min-width="130" />
        <el-table-column label="退货数量" width="110">
          <template #default="{ row }">{{ row.quantity }} {{ row.unit || '' }}</template>
        </el-table-column>
        <el-table-column prop="reason" label="退货原因" min-width="140">
          <template #default="{ row }">{{ row.reason || '-' }}</template>
        </el-table-column>
        <el-table-column label="退货时间" min-width="160">
          <template #default="{ row }">{{ formatTime(row.returnTime) }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="120">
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

    <el-dialog v-model="dialogVisible" title="新增退货" width="580px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="退货批次" prop="batchId">
          <el-select v-model="form.batchId" filterable placeholder="请选择检验不合格或已入库批次" style="width: 100%" @change="onBatchChange">
            <el-option v-for="b in returnableBatches" :key="b.id"
              :label="`${b.batchNo} · ${b.materialName || ''} · ${batchStatusLabel(b.status)} · 可退 ${remainingReturnable(b)}${b.materialUnit || ''}`"
              :value="b.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="selectedBatch" label="批次信息">
          <el-descriptions :column="2" border size="small" style="width: 100%">
            <el-descriptions-item label="状态">{{ batchStatusLabel(selectedBatch.status) }}</el-descriptions-item>
            <el-descriptions-item label="供应商">{{ selectedBatch.supplierName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="净重">{{ selectedBatch.netWeight }} {{ selectedBatch.materialUnit || '' }}</el-descriptions-item>
            <el-descriptions-item label="已退数量">{{ selectedBatch.returnedQuantity ?? 0 }} {{ selectedBatch.materialUnit || '' }}</el-descriptions-item>
            <el-descriptions-item label="可退数量">{{ remainingReturnable(selectedBatch) }} {{ selectedBatch.materialUnit || '' }}</el-descriptions-item>
          </el-descriptions>
        </el-form-item>
        <el-form-item label="退货数量" prop="quantity">
          <el-input-number v-model="form.quantity" :min="0.001" :precision="3" style="width: 100%" />
          <span class="form-tip">不合格批次按剩余可退数量（净重-已退数量）继续退货；已入库批次按当前库存，可部分退货</span>
        </el-form-item>
        <el-form-item label="退货原因" prop="reason">
          <el-input v-model="form.reason" type="textarea" :rows="2" placeholder="如 检验不合格 / 质量异议" />
        </el-form-item>
        <el-form-item label="退货时间" prop="returnTime">
          <el-date-picker v-model="form.returnTime" type="datetime" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">确认退货</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createReturn,
  fetchBatches,
  fetchMaterialOptions,
  fetchReturns,
  fetchSupplierOptions,
  type BatchItem,
  type MaterialOption,
  type ReturnItem,
  type SupplierOption
} from '@/api/m4'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<ReturnItem[]>([])
const total = ref(0)
const materialOptions = ref<MaterialOption[]>([])
const supplierOptions = ref<SupplierOption[]>([])
const timeRange = ref<[Date, Date] | null>(null)
const query = reactive({
  page: 1,
  size: 10,
  materialId: undefined as number | undefined,
  supplierId: undefined as number | undefined
})

function batchStatusLabel(status: string): string {
  if (status === 'REJECTED') return '检验不合格'
  if (status === 'IN_STOCK') return '已入库'
  if (status === 'RETURNED') return '已退货'
  return status
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchReturns({
      page: query.page,
      size: query.size,
      materialId: query.materialId,
      supplierId: query.supplierId,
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
  query.materialId = undefined
  query.supplierId = undefined
  timeRange.value = null
  loadData(1)
}

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const returnableBatches = ref<BatchItem[]>([])
const form = reactive({
  batchId: undefined as number | undefined,
  quantity: 0,
  reason: '',
  returnTime: new Date(),
  remark: ''
})
const rules: FormRules = {
  batchId: [{ required: true, message: '请选择退货批次', trigger: 'change' }],
  quantity: [{ required: true, message: '请输入退货数量', trigger: 'blur' }],
  returnTime: [{ required: true, message: '请选择退货时间', trigger: 'change' }]
}
const selectedBatch = computed(() => returnableBatches.value.find((b) => b.id === form.batchId))

function remainingReturnable(batch: BatchItem): number {
  if (batch.status === 'REJECTED') {
    return Math.max(Number(batch.netWeight || 0) - Number(batch.returnedQuantity || 0), 0)
  }
  return Number(batch.stockQuantity || 0)
}

function onBatchChange() {
  const batch = selectedBatch.value
  if (!batch) return
  form.quantity = remainingReturnable(batch)
}

async function openCreate() {
  form.batchId = undefined
  form.quantity = 0
  form.reason = ''
  form.returnTime = new Date()
  form.remark = ''
  try {
    const [rejected, inStock] = await Promise.all([
      fetchBatches({ page: 1, size: 100, status: 'REJECTED' }),
      fetchBatches({ page: 1, size: 100, status: 'IN_STOCK' })
    ])
    returnableBatches.value = [...rejected.list, ...inStock.list]
  } catch {
    returnableBatches.value = []
  }
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await createReturn({
      batchId: form.batchId as number,
      quantity: form.quantity,
      reason: form.reason || undefined,
      returnTime: (form.returnTime as Date).toISOString(),
      remark: form.remark || undefined
    })
    ElMessage.success('退货已登记')
    dialogVisible.value = false
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  const [materials, suppliers] = await Promise.all([
    fetchMaterialOptions().catch(() => [] as MaterialOption[]),
    fetchSupplierOptions().catch(() => [] as SupplierOption[])
  ])
  materialOptions.value = materials
  supplierOptions.value = suppliers
  await loadData()
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 14px;
}
</style>
