<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <el-tab-pane label="库存汇总" name="summary">
          <el-alert type="info" :closable="false" class="rule-tip"
            title="库存按站点/材料/批次汇总（假设单仓、单计量单位）；库存低于材料档案安全库存时给出预警。" />
          <div class="toolbar">
            <el-input v-model="summaryKeyword" placeholder="材料名称 / 编码" clearable style="width: 210px" @keyup.enter="loadSummary" />
            <el-button type="primary" @click="loadSummary">查询</el-button>
            <el-button @click="resetSummary">重置</el-button>
            <span class="spacer" />
            <el-button v-if="auth.hasPerm('m4:inventory:issue')" type="primary" :icon="Plus" @click="openIssueDialog()">手工领用</el-button>
            <el-button v-if="auth.hasPerm('m4:inventory:backflush')" type="primary" plain @click="openBackflushDialog">任务倒冲</el-button>
            <el-button v-if="auth.hasPerm('m4:inventory:loss')" type="warning" plain @click="openLossDialog()">损耗登记</el-button>
          </div>
          <el-table v-loading="summaryLoading" :data="summaryRows" border stripe>
            <el-table-column prop="materialName" label="材料" min-width="130" />
            <el-table-column prop="materialCode" label="编码" min-width="100">
              <template #default="{ row }">{{ row.materialCode || '-' }}</template>
            </el-table-column>
            <el-table-column label="类别" width="105">
              <template #default="{ row }">{{ materialTypeLabel(row.materialType) }}</template>
            </el-table-column>
            <el-table-column prop="unit" label="单位" width="70" />
            <el-table-column prop="totalQuantity" label="当前库存" width="110" />
            <el-table-column prop="safetyStock" label="安全库存" width="105" />
            <el-table-column label="库存预警" width="105">
              <template #default="{ row }">
                <el-tag v-if="row.belowSafety" type="danger" size="small">低于安全库存</el-tag>
                <el-tag v-else type="success" size="small">正常</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="batchCount" label="批次数" width="80" />
            <el-table-column label="操作" width="95" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="viewBatches(row)">查看批次</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="批次库存" name="batches">
          <div class="toolbar">
            <el-select v-model="batchMaterialId" filterable clearable placeholder="选择材料查看批次库存" style="width: 240px" @change="loadBatchStocks">
              <el-option v-for="m in materialOptions" :key="m.id" :label="`${m.materialName}（${m.unit}）`" :value="m.id" />
            </el-select>
            <el-button type="primary" :disabled="!batchMaterialId" @click="loadBatchStocks">刷新</el-button>
          </div>
          <el-table v-loading="batchStockLoading" :data="batchStocks" border stripe>
            <el-table-column prop="batchNo" label="批次号" min-width="150" />
            <el-table-column prop="materialName" label="材料" min-width="120" />
            <el-table-column prop="quantity" label="批次库存" width="110" />
            <el-table-column prop="unit" label="单位" width="75" />
            <el-table-column label="入库时间" min-width="160">
              <template #default="{ row }">{{ row.inboundTime ? formatTime(row.inboundTime) : '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m4:inventory:issue')" link type="primary" @click="openIssueDialog(row)">领用</el-button>
                <el-button v-if="auth.hasPerm('m4:inventory:loss')" link type="warning" @click="openLossDialog(row)">损耗</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="库存流水" name="ledger">
          <div class="toolbar">
            <el-select v-model="ledgerQuery.materialId" filterable clearable placeholder="全部材料" style="width: 200px">
              <el-option v-for="m in materialOptions" :key="m.id" :label="m.materialName" :value="m.id" />
            </el-select>
            <el-select v-model="ledgerQuery.bizType" placeholder="全部业务类型" clearable style="width: 150px">
              <el-option v-for="t in ledgerTypes" :key="t.value" :label="t.label" :value="t.value" />
            </el-select>
            <el-button type="primary" @click="loadLedger(1)">查询</el-button>
            <el-button @click="resetLedger">重置</el-button>
          </div>
          <el-table v-loading="ledgerLoading" :data="ledgerRows" border stripe>
            <el-table-column label="发生时间" min-width="160">
              <template #default="{ row }">{{ formatTime(row.occurredAt) }}</template>
            </el-table-column>
            <el-table-column prop="materialName" label="材料" min-width="110" />
            <el-table-column prop="batchNo" label="批次号" min-width="140">
              <template #default="{ row }">{{ row.batchNo || '-' }}</template>
            </el-table-column>
            <el-table-column label="业务类型" width="110">
              <template #default="{ row }">{{ ledgerTypeLabel(row.bizType) }}</template>
            </el-table-column>
            <el-table-column label="方向" width="75">
              <template #default="{ row }">
                <el-tag :type="row.direction === 'IN' ? 'success' : 'warning'" size="small">{{ row.direction === 'IN' ? '入库' : '出库' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="数量" width="100">
              <template #default="{ row }">{{ row.quantity }} {{ row.unit || '' }}</template>
            </el-table-column>
            <el-table-column prop="referenceNo" label="关联单号" min-width="140">
              <template #default="{ row }">{{ row.referenceNo || '-' }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="130">
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="ledgerQuery.page"
              v-model:page-size="ledgerQuery.size"
              :total="ledgerTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadLedger()"
              @size-change="loadLedger(1)"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="领用与倒冲" name="issues">
          <div class="toolbar">
            <el-select v-model="issueQuery.issueType" placeholder="全部类型" clearable style="width: 130px">
              <el-option label="手工领用" value="MANUAL" />
              <el-option label="任务倒冲" value="BACKFLUSH" />
            </el-select>
            <el-select v-model="issueQuery.materialId" filterable clearable placeholder="全部材料" style="width: 180px">
              <el-option v-for="m in materialOptions" :key="m.id" :label="m.materialName" :value="m.id" />
            </el-select>
            <el-button type="primary" @click="loadIssues(1)">查询</el-button>
            <el-button @click="resetIssues">重置</el-button>
            <span class="spacer" />
            <el-button v-if="auth.hasPerm('m4:inventory:issue')" type="primary" :icon="Plus" @click="openIssueDialog()">手工领用</el-button>
            <el-button v-if="auth.hasPerm('m4:inventory:backflush')" type="primary" plain @click="openBackflushDialog">任务倒冲</el-button>
          </div>
          <el-alert v-if="lastBackflush" type="success" :closable="true" class="rule-tip" @close="lastBackflush = null"
            :title="`最近倒冲：任务 ${lastBackflush.taskNo} · ${lastBackflush.recipeName} V${lastBackflush.recipeVersionNo} · 方量 ${lastBackflush.taskVolume} m³`" />
          <el-table v-if="lastBackflush && lastBackflush.issues.length > 0" :data="lastBackflush.issues" border size="small" class="section-table">
            <el-table-column prop="materialName" label="倒冲材料" min-width="120" />
            <el-table-column label="理论用量" width="120">
              <template #default="{ row }">{{ row.theoreticalQuantity }} {{ row.unit || '' }}</template>
            </el-table-column>
            <el-table-column label="实际用量" width="120">
              <template #default="{ row }">{{ row.quantity }} {{ row.unit || '' }}</template>
            </el-table-column>
            <el-table-column label="差异(实际-理论)" width="140">
              <template #default="{ row }">{{ row.diffQuantity ?? '-' }} {{ row.unit || '' }}</template>
            </el-table-column>
          </el-table>
          <el-table v-loading="issueLoading" :data="issueRows" border stripe>
            <el-table-column prop="issueNo" label="领用单号" min-width="145" />
            <el-table-column label="类型" width="90">
              <template #default="{ row }">
                <el-tag :type="row.issueType === 'BACKFLUSH' ? 'primary' : 'info'" size="small">
                  {{ row.issueType === 'BACKFLUSH' ? '任务倒冲' : '手工领用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="materialName" label="材料" min-width="110" />
            <el-table-column label="实际用量" width="110">
              <template #default="{ row }">{{ row.quantity }} {{ row.unit || '' }}</template>
            </el-table-column>
            <el-table-column label="理论用量" width="110">
              <template #default="{ row }">{{ row.theoreticalQuantity ?? '-' }}</template>
            </el-table-column>
            <el-table-column label="差异" width="100">
              <template #default="{ row }">{{ row.diffQuantity ?? '-' }}</template>
            </el-table-column>
            <el-table-column label="任务单" width="90">
              <template #default="{ row }">{{ row.taskId ? `#${row.taskId}` : '-' }}</template>
            </el-table-column>
            <el-table-column label="发生时间" min-width="160">
              <template #default="{ row }">{{ formatTime(row.occurredAt) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="120">
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="issueQuery.page"
              v-model:page-size="issueQuery.size"
              :total="issueTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadIssues()"
              @size-change="loadIssues(1)"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="issueDialogVisible" title="手工领用" width="560px" destroy-on-close>
      <el-form ref="issueFormRef" :model="issueForm" :rules="issueRules" label-width="100px">
        <el-form-item label="材料" prop="materialId">
          <el-select v-model="issueForm.materialId" filterable placeholder="请选择材料" style="width: 100%" @change="onIssueMaterialChange">
            <el-option v-for="m in materialOptions" :key="m.id" :label="`${m.materialName}（${m.unit}）`" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="领用批次" prop="batchId">
          <el-select v-model="issueForm.batchId" clearable placeholder="可不指定，按 FIFO 从最早批次出库" style="width: 100%">
            <el-option v-for="b in issueBatchOptions" :key="b.id"
              :label="`${b.batchNo} · 可用 ${b.stockQuantity ?? 0} ${b.materialUnit || ''}`" :value="b.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="领用数量" prop="quantity">
          <el-input-number v-model="issueForm.quantity" :min="0.001" :precision="3" style="width: 100%" />
          <span class="form-tip">按材料档案单位记录</span>
        </el-form-item>
        <el-form-item label="发生时间" prop="occurredAt">
          <el-date-picker v-model="issueForm.occurredAt" type="datetime" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="issueForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="issueDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitIssue">确认领用</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="backflushDialogVisible" title="按任务倒冲" width="660px" destroy-on-close>
      <el-alert type="info" :closable="false" class="dialog-tip"
        title="理论用量 = M3 配方明细理论用量(kg/m³) × M2 任务方量(m³) 换算为材料档案单位；默认实际用量=理论用量，可在下方按材料填写实际用量记录差异（理论用量不含损耗率）。" />
      <el-form label-width="100px">
        <el-form-item label="生产任务">
          <el-select v-model="backflushTaskId" filterable placeholder="请选择任务单" style="width: 100%">
            <el-option v-for="t in backflushTasks" :key="t.id"
              :label="`${t.taskNo} · ${t.strengthGrade} · ${t.volume}m³ · ${t.bound ? `配方版本 V${t.recipeVersionNo}` : '未绑定配方版本'}`"
              :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="selectedBackflushTask">
          <el-descriptions :column="2" border size="small" style="width: 100%">
            <el-descriptions-item label="任务方量">{{ selectedBackflushTask.volume }} m³</el-descriptions-item>
            <el-descriptions-item label="任务状态">{{ taskStatusLabel(selectedBackflushTask.status) }}</el-descriptions-item>
            <el-descriptions-item label="配方版本" :span="2">
              {{ selectedBackflushTask.bound ? `V${selectedBackflushTask.recipeVersionNo}（${selectedBackflushTask.recipeVersionStatus}）` : '未绑定' }}
            </el-descriptions-item>
          </el-descriptions>
        </el-form-item>
        <el-form-item v-if="selectedBackflushTask && !selectedBackflushTask.bound">
          <el-alert type="warning" :closable="false"
            title="该任务单未绑定配方版本，不执行倒冲。请先在「M2 生产任务单」中为该任务绑定 M3 配方版本。" />
        </el-form-item>
        <el-form-item v-if="selectedBackflushTask && selectedBackflushTask.bound" label="实际用量覆盖">
          <div class="override-box">
            <div v-for="(row, index) in overrideRows" :key="index" class="override-row">
              <el-input v-model="row.materialName" placeholder="配方材料名称" style="width: 45%" />
              <el-input-number v-model="row.actualQuantity" :min="0" :precision="3" style="width: 40%" />
              <el-button link type="danger" @click="overrideRows.splice(index, 1)">移除</el-button>
            </div>
            <el-button link type="primary" @click="overrideRows.push({ materialName: '', actualQuantity: 0 })">+ 添加覆盖材料</el-button>
            <div class="form-tip">不填则实际用量默认等于理论用量；覆盖仅针对本次倒冲，所有材料实际用量不能超过库存。</div>
          </div>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="backflushRemark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="backflushDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting"
          :disabled="!selectedBackflushTask || !selectedBackflushTask.bound" @click="submitBackflush">执行倒冲</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="lossDialogVisible" title="损耗登记" width="540px" destroy-on-close>
      <el-form ref="lossFormRef" :model="lossForm" :rules="lossRules" label-width="100px">
        <el-form-item label="入库批次" prop="batchId">
          <el-select v-model="lossForm.batchId" filterable placeholder="请选择已入库批次" style="width: 100%">
            <el-option v-for="b in inStockBatches" :key="b.id"
              :label="`${b.batchNo} · ${b.materialName || ''} · 库存 ${b.stockQuantity ?? 0}`" :value="b.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="损耗数量" prop="quantity">
          <el-input-number v-model="lossForm.quantity" :min="0.001" :precision="3" style="width: 100%" />
        </el-form-item>
        <el-form-item label="发生时间" prop="occurredAt">
          <el-date-picker v-model="lossForm.occurredAt" type="datetime" style="width: 100%" />
        </el-form-item>
        <el-form-item label="损耗原因" prop="reason">
          <el-input v-model="lossForm.reason" type="textarea" :rows="2" placeholder="如 受潮结块 / 撒漏" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="lossDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitLoss">确认登记</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createIssue,
  createLoss,
  executeBackflush,
  fetchBackflushTasks,
  fetchBatchStock,
  fetchBatches,
  fetchIssues,
  fetchLedger,
  fetchMaterialOptions,
  fetchStockSummary,
  type BackflushResult,
  type BackflushTaskOption,
  type BatchItem,
  type BatchStockItem,
  type IssueItem,
  type LedgerItem,
  type MaterialOption,
  type StockSummary
} from '@/api/m4'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const activeTab = ref('summary')
const submitting = ref(false)
const materialOptions = ref<MaterialOption[]>([])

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

const ledgerTypes = [
  { label: '入库', value: 'INBOUND' },
  { label: '手工领用', value: 'ISSUE' },
  { label: '任务倒冲', value: 'BACKFLUSH' },
  { label: '退货', value: 'RETURN' },
  { label: '损耗', value: 'LOSS' },
  { label: '盘盈', value: 'STOCKTAKE_GAIN' },
  { label: '盘亏', value: 'STOCKTAKE_LOSS' }
]
function ledgerTypeLabel(type: string): string {
  return ledgerTypes.find((t) => t.value === type)?.label || type
}
function taskStatusLabel(status: string): string {
  const map: Record<string, string> = {
    DRAFT: '草稿',
    DISPATCHED: '已下发',
    IN_PRODUCTION: '生产中',
    COMPLETED: '已完成',
    CANCELLED: '已取消'
  }
  return map[status] || status
}

// ---------- 库存汇总 ----------
const summaryLoading = ref(false)
const summaryRows = ref<StockSummary[]>([])
const summaryKeyword = ref('')

async function loadSummary() {
  summaryLoading.value = true
  try {
    summaryRows.value = await fetchStockSummary({ keyword: summaryKeyword.value || undefined })
  } finally {
    summaryLoading.value = false
  }
}
function resetSummary() {
  summaryKeyword.value = ''
  loadSummary()
}
function viewBatches(row: StockSummary) {
  batchMaterialId.value = row.materialId
  activeTab.value = 'batches'
  loadBatchStocks()
}

// ---------- 批次库存 ----------
const batchStockLoading = ref(false)
const batchStocks = ref<BatchStockItem[]>([])
const batchMaterialId = ref<number | undefined>(undefined)

async function loadBatchStocks() {
  if (!batchMaterialId.value) {
    batchStocks.value = []
    return
  }
  batchStockLoading.value = true
  try {
    batchStocks.value = await fetchBatchStock(batchMaterialId.value)
  } finally {
    batchStockLoading.value = false
  }
}

// ---------- 库存流水 ----------
const ledgerLoading = ref(false)
const ledgerRows = ref<LedgerItem[]>([])
const ledgerTotal = ref(0)
const ledgerQuery = reactive({ page: 1, size: 10, materialId: undefined as number | undefined, bizType: '' })

async function loadLedger(page?: number) {
  if (page) ledgerQuery.page = page
  ledgerLoading.value = true
  try {
    const result = await fetchLedger({
      page: ledgerQuery.page,
      size: ledgerQuery.size,
      materialId: ledgerQuery.materialId,
      bizType: ledgerQuery.bizType || undefined
    })
    ledgerRows.value = result.list
    ledgerTotal.value = result.total
  } finally {
    ledgerLoading.value = false
  }
}
function resetLedger() {
  ledgerQuery.materialId = undefined
  ledgerQuery.bizType = ''
  loadLedger(1)
}

// ---------- 领用与倒冲 ----------
const issueLoading = ref(false)
const issueRows = ref<IssueItem[]>([])
const issueTotal = ref(0)
const issueQuery = reactive({ page: 1, size: 10, issueType: '', materialId: undefined as number | undefined })

async function loadIssues(page?: number) {
  if (page) issueQuery.page = page
  issueLoading.value = true
  try {
    const result = await fetchIssues({
      page: issueQuery.page,
      size: issueQuery.size,
      issueType: issueQuery.issueType || undefined,
      materialId: issueQuery.materialId
    })
    issueRows.value = result.list
    issueTotal.value = result.total
  } finally {
    issueLoading.value = false
  }
}
function resetIssues() {
  issueQuery.issueType = ''
  issueQuery.materialId = undefined
  loadIssues(1)
}

async function refreshStockViews() {
  await Promise.all([
    loadSummary(),
    loadLedger(),
    loadIssues(),
    batchMaterialId.value ? loadBatchStocks() : Promise.resolve()
  ])
}

function onTabChange(name: string | number) {
  if (name === 'summary') loadSummary()
  if (name === 'batches' && batchMaterialId.value) loadBatchStocks()
  if (name === 'ledger') loadLedger()
  if (name === 'issues') loadIssues()
}

// ---------- 手工领用 ----------
const issueDialogVisible = ref(false)
const issueFormRef = ref<FormInstance>()
const issueBatchOptions = ref<BatchItem[]>([])
const issueForm = reactive({
  materialId: undefined as number | undefined,
  batchId: undefined as number | undefined,
  quantity: 0,
  occurredAt: new Date(),
  remark: ''
})
const issueRules: FormRules = {
  materialId: [{ required: true, message: '请选择材料', trigger: 'change' }],
  quantity: [{ required: true, message: '请输入领用数量', trigger: 'blur' }],
  occurredAt: [{ required: true, message: '请选择发生时间', trigger: 'change' }]
}

async function loadIssueBatchOptions(materialId?: number) {
  if (!materialId) {
    issueBatchOptions.value = []
    return
  }
  try {
    const result = await fetchBatches({ page: 1, size: 100, materialId, status: 'IN_STOCK' })
    issueBatchOptions.value = result.list.filter((b) => (b.stockQuantity ?? 0) > 0)
  } catch {
    issueBatchOptions.value = []
  }
}

async function openIssueDialog(stock?: BatchStockItem) {
  issueForm.materialId = stock ? stock.materialId : batchMaterialId.value
  issueForm.batchId = stock ? stock.batchId : undefined
  issueForm.quantity = 0
  issueForm.occurredAt = new Date()
  issueForm.remark = ''
  await loadIssueBatchOptions(issueForm.materialId)
  issueDialogVisible.value = true
}

async function onIssueMaterialChange(materialId?: number) {
  issueForm.batchId = undefined
  await loadIssueBatchOptions(materialId)
}

async function submitIssue() {
  if (!issueFormRef.value) return
  const valid = await issueFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await createIssue({
      materialId: issueForm.materialId as number,
      batchId: issueForm.batchId,
      quantity: issueForm.quantity,
      occurredAt: (issueForm.occurredAt as Date).toISOString(),
      remark: issueForm.remark || undefined
    })
    ElMessage.success('领用已登记')
    issueDialogVisible.value = false
    await refreshStockViews()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 任务倒冲 ----------
const backflushDialogVisible = ref(false)
const backflushTasks = ref<BackflushTaskOption[]>([])
const backflushTaskId = ref<number | undefined>(undefined)
const overrideRows = ref<{ materialName: string; actualQuantity: number }[]>([])
const backflushRemark = ref('')
const lastBackflush = ref<BackflushResult | null>(null)
const selectedBackflushTask = computed(() =>
  backflushTasks.value.find((t) => t.id === backflushTaskId.value)
)

async function openBackflushDialog() {
  backflushTaskId.value = undefined
  overrideRows.value = []
  backflushRemark.value = ''
  try {
    backflushTasks.value = await fetchBackflushTasks()
  } catch {
    backflushTasks.value = []
  }
  backflushDialogVisible.value = true
}

async function submitBackflush() {
  const task = selectedBackflushTask.value
  if (!task) return
  if (!task.bound) {
    ElMessage.warning('任务单未绑定配方版本，不执行倒冲')
    return
  }
  const overrides = overrideRows.value
    .filter((row) => row.materialName.trim())
    .map((row) => ({ materialName: row.materialName.trim(), actualQuantity: row.actualQuantity }))
  submitting.value = true
  try {
    const result = await executeBackflush({
      taskId: task.id,
      overrides: overrides.length > 0 ? overrides : undefined,
      remark: backflushRemark.value || undefined
    })
    lastBackflush.value = result
    ElMessage.success(`倒冲完成，共生成 ${result.issues.length} 条领用记录`)
    backflushDialogVisible.value = false
    activeTab.value = 'issues'
    await refreshStockViews()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 损耗登记 ----------
const lossDialogVisible = ref(false)
const lossFormRef = ref<FormInstance>()
const inStockBatches = ref<BatchItem[]>([])
const lossForm = reactive({
  batchId: undefined as number | undefined,
  quantity: 0,
  occurredAt: new Date(),
  reason: ''
})
const lossRules: FormRules = {
  batchId: [{ required: true, message: '请选择批次', trigger: 'change' }],
  quantity: [{ required: true, message: '请输入损耗数量', trigger: 'blur' }],
  occurredAt: [{ required: true, message: '请选择发生时间', trigger: 'change' }]
}

async function openLossDialog(stock?: BatchStockItem) {
  lossForm.batchId = stock?.batchId
  lossForm.quantity = 0
  lossForm.occurredAt = new Date()
  lossForm.reason = ''
  try {
    const result = await fetchBatches({ page: 1, size: 100, status: 'IN_STOCK' })
    inStockBatches.value = result.list
  } catch {
    inStockBatches.value = []
  }
  lossDialogVisible.value = true
}

async function submitLoss() {
  if (!lossFormRef.value) return
  const valid = await lossFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await createLoss({
      batchId: lossForm.batchId as number,
      quantity: lossForm.quantity,
      occurredAt: (lossForm.occurredAt as Date).toISOString(),
      reason: lossForm.reason || undefined
    })
    ElMessage.success('损耗已登记')
    lossDialogVisible.value = false
    await refreshStockViews()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  materialOptions.value = await fetchMaterialOptions().catch(() => [])
  await Promise.all([loadSummary(), loadLedger(), loadIssues()])
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 14px;
}
.dialog-tip {
  margin-bottom: 14px;
}
.section-table {
  margin-bottom: 14px;
}
.override-box {
  width: 100%;
}
.override-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
</style>
