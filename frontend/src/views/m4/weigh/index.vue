<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="过磅记录" name="weigh">
          <el-alert type="info" :closable="false" class="rule-tip"
            title="当前无地磅设备，默认手工录入毛重/皮重/净重（净重=毛重-皮重）。DATABASE / API / FILE 为预留地磅读取适配扩展点，Q-06 现场联调待做；过磅操作进入操作审计。" />
          <div class="toolbar">
            <el-input v-model="weighQuery.keyword" placeholder="磅单号 / 车号" clearable style="width: 190px" @keyup.enter="loadWeighs(1)" />
            <el-select v-model="weighQuery.status" placeholder="全部状态" clearable style="width: 130px">
              <el-option label="已过磅" value="WEIGHED" />
              <el-option label="已入库" value="INBOUND" />
              <el-option label="已退货" value="RETURNED" />
            </el-select>
            <el-button type="primary" @click="loadWeighs(1)">查询</el-button>
            <el-button @click="resetWeighQuery">重置</el-button>
            <span class="spacer" />
            <el-button @click="openAdapterDialog">地磅适配器</el-button>
            <el-button v-if="auth.hasPerm('m4:weigh:create')" type="primary" :icon="Plus" @click="openWeighCreate">手工过磅</el-button>
          </div>
          <el-table v-loading="weighLoading" :data="weighs" border stripe>
            <el-table-column prop="billNo" label="磅单号" min-width="140" />
            <el-table-column prop="vehicleNo" label="车号" width="100" />
            <el-table-column prop="materialName" label="材料" min-width="100" />
            <el-table-column prop="supplierName" label="供应商" min-width="120" />
            <el-table-column prop="orderNo" label="采购单号" min-width="130">
              <template #default="{ row }">{{ row.orderNo || '-' }}</template>
            </el-table-column>
            <el-table-column prop="grossWeight" label="毛重" width="85" />
            <el-table-column prop="tareWeight" label="皮重" width="85" />
            <el-table-column prop="netWeight" label="净重" width="85" />
            <el-table-column label="过磅时间" min-width="160">
              <template #default="{ row }">{{ formatTime(row.weighedAt) }}</template>
            </el-table-column>
            <el-table-column label="磅单照片" width="95">
              <template #default="{ row }">
                <el-link v-if="safePhotoUrl(row.photoUrl)" :href="safePhotoUrl(row.photoUrl)" target="_blank"
                  rel="noopener noreferrer" type="primary">查看</el-link>
                <span v-else-if="row.photoUrl">地址无效</span>
                <span v-else>-</span>
              </template>
            </el-table-column>
            <el-table-column prop="source" label="来源" width="85" />
            <el-table-column label="状态" width="85">
              <template #default="{ row }">
                <el-tag :type="weighStatusTag(row.status)" size="small">{{ weighStatusLabel(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="95" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m4:inspection:create') && row.status === 'WEIGHED'" link type="primary" @click="openInspect(row)">进厂检验</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="weighQuery.page"
              v-model:page-size="weighQuery.size"
              :total="weighTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadWeighs()"
              @size-change="loadWeighs(1)"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="批次与入库" name="batch">
          <el-alert type="info" :closable="false" class="rule-tip"
            title="检验合格后生成待入库批次；入库写入库存余额与入库流水。检验不合格批次禁止入库，可到退货页登记退货（完整不合格评审留 M6）。" />
          <div class="toolbar">
            <el-input v-model="batchQuery.keyword" placeholder="批次号" clearable style="width: 190px" @keyup.enter="loadBatches(1)" />
            <el-select v-model="batchQuery.status" placeholder="全部状态" clearable style="width: 130px">
              <el-option label="待入库" value="PENDING_INBOUND" />
              <el-option label="检验不合格" value="REJECTED" />
              <el-option label="已入库" value="IN_STOCK" />
              <el-option label="已退货" value="RETURNED" />
            </el-select>
            <el-button type="primary" @click="loadBatches(1)">查询</el-button>
            <el-button @click="resetBatchQuery">重置</el-button>
          </div>
          <el-table v-loading="batchLoading" :data="batches" border stripe>
            <el-table-column prop="batchNo" label="批次号" min-width="145" />
            <el-table-column prop="materialName" label="材料" min-width="100" />
            <el-table-column prop="supplierName" label="供应商" min-width="120" />
            <el-table-column label="净重" width="95">
              <template #default="{ row }">{{ row.netWeight }} {{ row.materialUnit || '' }}</template>
            </el-table-column>
            <el-table-column prop="moistureContent" label="含水率(%)" width="95" />
            <el-table-column label="检验结论" width="95">
              <template #default="{ row }">
                <el-tag :type="row.inspectionConclusion === 'PASS' ? 'success' : 'danger'" size="small">
                  {{ row.inspectionConclusion === 'PASS' ? '合格' : '不合格' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="105">
              <template #default="{ row }">
                <el-tag :type="batchStatusTag(row.status)" size="small">{{ batchStatusLabel(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="入库时间" min-width="160">
              <template #default="{ row }">{{ row.inboundTime ? formatTime(row.inboundTime) : '-' }}</template>
            </el-table-column>
            <el-table-column label="当前库存" width="95">
              <template #default="{ row }">{{ row.stockQuantity ?? '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="100" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m4:batch:inbound') && row.status === 'PENDING_INBOUND'" link type="success" @click="onInbound(row)">入库</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="batchQuery.page"
              v-model:page-size="batchQuery.size"
              :total="batchTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadBatches()"
              @size-change="loadBatches(1)"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="快检项目配置" name="items">
          <div class="toolbar">
            <el-button type="primary" @click="loadInspectionItems">刷新</el-button>
            <span class="spacer" />
            <el-button v-if="auth.hasPerm('m4:inspection:config')" type="primary" :icon="Plus" @click="openItemCreate">新增快检项目</el-button>
          </div>
          <el-table v-loading="itemLoading" :data="inspectionItems" border stripe>
            <el-table-column prop="itemName" label="快检项目" min-width="140" />
            <el-table-column prop="itemCode" label="项目编码" min-width="110">
              <template #default="{ row }">{{ row.itemCode || '-' }}</template>
            </el-table-column>
            <el-table-column label="适用材料类别" width="130">
              <template #default="{ row }">{{ row.materialType ? materialTypeLabel(row.materialType) : '全部' }}</template>
            </el-table-column>
            <el-table-column prop="unit" label="单位" width="90">
              <template #default="{ row }">{{ row.unit || '-' }}</template>
            </el-table-column>
            <el-table-column prop="sortOrder" label="排序" width="75" />
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="140">
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m4:inspection:config')" link type="primary" @click="openItemEdit(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="weighDialogVisible" title="手工过磅" width="620px" destroy-on-close>
      <el-alert type="warning" :closable="false" class="dialog-tip"
        title="当前为手工过磅模式；地磅设备接入（Q-06）后可改用 DATABASE / API / FILE 适配器读取。" />
      <el-form ref="weighFormRef" :model="weighForm" :rules="weighRules" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="车号" prop="vehicleNo">
              <el-input v-model="weighForm.vehicleNo" placeholder="如 京A12345" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="过磅时间" prop="weighedAt">
              <el-date-picker v-model="weighForm.weighedAt" type="datetime" placeholder="选择过磅时间" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="材料" prop="materialId">
              <el-select v-model="weighForm.materialId" filterable placeholder="请选择材料档案" style="width: 100%" @change="onMaterialOrSupplierChange">
                <el-option v-for="m in materialOptions" :key="m.id" :label="`${m.materialName}（${m.unit}）`" :value="m.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="供应商" prop="supplierId">
              <el-select v-model="weighForm.supplierId" filterable placeholder="请选择供应商" style="width: 100%" @change="onMaterialOrSupplierChange">
                <el-option v-for="s in supplierOptions" :key="s.id" :label="`${s.name}（${s.code}）`" :value="s.id" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="采购订单" prop="purchaseOrderId">
              <el-select v-model="weighForm.purchaseOrderId" filterable clearable placeholder="可选，关联已下单/已到货采购单" style="width: 100%" @change="onPurchaseOrderChange">
                <el-option v-for="o in purchaseOrderOptions" :key="o.id"
                  :label="`${o.orderNo} · ${o.supplierName || ''} / ${o.materialName || ''}`" :value="o.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="到货预约" prop="appointmentId">
              <el-select v-model="weighForm.appointmentId" filterable clearable placeholder="可选，关联待预约到货" style="width: 100%" @change="onAppointmentChange">
                <el-option v-for="a in appointmentOptions" :key="a.id"
                  :label="`${a.appointmentNo} · ${formatTime(a.appointmentTime)}`" :value="a.id" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="毛重" prop="grossWeight">
              <el-input-number v-model="weighForm.grossWeight" :min="0.001" :precision="3" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="皮重" prop="tareWeight">
              <el-input-number v-model="weighForm.tareWeight" :min="0" :precision="3" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="净重" prop="netWeight">
              <el-input-number v-model="weighForm.netWeight" :min="0" :precision="3" disabled style="width: 100%" />
              <span class="form-tip">毛重 - 皮重</span>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="磅单照片" prop="photoUrl">
          <el-input v-model="weighForm.photoUrl" placeholder="仅支持 http:// 或 https:// 照片地址（预留照片位，当前不提供上传）" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="weighForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="weighDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitWeigh">保存磅单</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="inspectDialogVisible" title="进厂检验" width="700px" destroy-on-close>
      <el-descriptions :column="3" border size="small" class="dialog-tip">
        <el-descriptions-item label="磅单号">{{ inspectTarget?.billNo }}</el-descriptions-item>
        <el-descriptions-item label="车号">{{ inspectTarget?.vehicleNo }}</el-descriptions-item>
        <el-descriptions-item label="材料">{{ inspectTarget?.materialName }}</el-descriptions-item>
        <el-descriptions-item label="供应商">{{ inspectTarget?.supplierName }}</el-descriptions-item>
        <el-descriptions-item label="净重">{{ inspectTarget?.netWeight }} {{ inspectTarget?.materialUnit || '' }}</el-descriptions-item>
        <el-descriptions-item label="过磅时间">{{ formatTime(inspectTarget?.weighedAt) }}</el-descriptions-item>
      </el-descriptions>
      <el-alert v-if="inspectItems.length === 0" type="warning" :closable="false" class="dialog-tip"
        title="当前材料类别未配置启用的快检项目，请先在「快检项目配置」中维护。" />
      <el-form ref="inspectFormRef" :model="inspectForm" :rules="inspectRules" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="含水率(%)" prop="moistureContent">
              <el-input-number v-model="inspectForm.moistureContent" :min="0" :max="100" :precision="3" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="检验时间" prop="inspectedAt">
              <el-date-picker v-model="inspectForm.inspectedAt" type="datetime" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-table v-if="inspectItems.length > 0" :data="inspectForm.items" border size="small" class="dialog-tip">
          <el-table-column prop="itemName" label="快检项目" min-width="130" />
          <el-table-column prop="unit" label="单位" width="80">
            <template #default="{ row }">{{ row.unit || '-' }}</template>
          </el-table-column>
          <el-table-column label="检验结果" min-width="140">
            <template #default="{ row }">
              <el-input v-model="row.resultValue" placeholder="录入快检结果" />
            </template>
          </el-table-column>
          <el-table-column label="是否合格" width="100">
            <template #default="{ row }">
              <el-switch v-model="row.qualified" active-text="合格" inactive-text="不合格" inline-prompt @change="onQualifiedChange" />
            </template>
          </el-table-column>
        </el-table>
        <el-form-item label="检验结论" prop="conclusion">
          <el-radio-group v-model="inspectForm.conclusion">
            <el-radio value="PASS">合格（允许入库）</el-radio>
            <el-radio value="FAIL">不合格（禁止入库，可退货）</el-radio>
          </el-radio-group>
          <span class="form-tip">存在不合格快检项时结论不能为合格；完整不合格评审留 M6</span>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="inspectForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="inspectDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" :disabled="inspectItems.length === 0" @click="submitInspect">提交检验</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="itemDialogVisible" :title="itemEditingId ? '编辑快检项目' : '新增快检项目'" width="560px" destroy-on-close>
      <el-form ref="itemFormRef" :model="itemForm" :rules="itemRules" label-width="110px">
        <el-form-item v-if="isAdmin && !itemEditingId" label="所属站点" prop="siteId">
          <el-select v-model="itemForm.siteId" placeholder="默认首个站点" clearable style="width: 100%">
            <el-option v-for="org in siteOptions" :key="org.id" :label="org.name" :value="org.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="项目名称" prop="itemName">
          <el-input v-model="itemForm.itemName" placeholder="如 含水率 / 含泥量 / 细度模数" />
        </el-form-item>
        <el-form-item label="项目编码" prop="itemCode">
          <el-input v-model="itemForm.itemCode" placeholder="可选" />
        </el-form-item>
        <el-form-item label="适用材料类别" prop="materialType">
          <el-select v-model="itemForm.materialType" clearable placeholder="留空表示适用全部类别" style="width: 100%">
            <el-option v-for="t in materialTypes" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="单位" prop="unit">
          <el-input v-model="itemForm.unit" placeholder="如 % / g / 目" />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="itemForm.sortOrder" :min="0" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="itemForm.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="itemForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="itemDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitItem">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="adapterDialogVisible" title="地磅读取适配器" width="620px" destroy-on-close>
      <el-alert type="info" :closable="false" class="dialog-tip"
        title="Q-06 现场联调待做：当前仅 MANUAL 手工过磅可用；DATABASE / API / FILE 为预留扩展点，调用将提示待联调。" />
      <el-table :data="adapters" border size="small">
        <el-table-column prop="source" label="方式" width="110" />
        <el-table-column label="可用" width="80">
          <template #default="{ row }">
            <el-tag :type="row.supported ? 'success' : 'info'" size="small">{{ row.supported ? '支持' : '预留' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="note" label="说明" min-width="220" />
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-button v-if="row.source !== 'MANUAL'" link type="primary" @click="onTestAdapter(row)">调用适配器</el-button>
            <span v-else>-</span>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="adapterDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createInspection,
  createInspectionItem,
  createWeighbill,
  fetchAppointments,
  fetchBatches,
  fetchInspectionItems,
  fetchMaterialOptions,
  fetchMaterials,
  fetchPurchaseOrders,
  fetchSupplierOptions,
  fetchWeighAdapters,
  fetchWeighbills,
  inboundBatch,
  readWeighbridge,
  updateInspectionItem,
  type AppointmentItem,
  type BatchItem,
  type InspectionItemConfig,
  type MaterialOption,
  type PurchaseItem,
  type SupplierOption,
  type WeighAdapter,
  type WeighItem
} from '@/api/m4'
import { fetchOrgOptions, type OrgOption } from '@/api/system'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const isAdmin = computed(() => auth.roles.includes('ADMIN'))
const activeTab = ref('weigh')
const submitting = ref(false)
const siteOptions = ref<OrgOption[]>([])
const materialOptions = ref<MaterialOption[]>([])
const supplierOptions = ref<SupplierOption[]>([])
const purchaseOrderOptions = ref<PurchaseItem[]>([])
const appointmentOptions = ref<AppointmentItem[]>([])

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

function weighStatusLabel(status: string): string {
  if (status === 'INBOUND') return '已入库'
  if (status === 'RETURNED') return '已退货'
  return '已过磅'
}
// 前端直链兜底：仅 http/https 地址渲染为可点击链接
function safePhotoUrl(url?: string): string {
  if (!url) return ''
  const trimmed = url.trim()
  return /^https?:\/\//i.test(trimmed) ? trimmed : ''
}
function weighStatusTag(status: string): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'INBOUND') return 'success'
  if (status === 'RETURNED') return 'danger'
  return 'warning'
}
function batchStatusLabel(status: string): string {
  const map: Record<string, string> = {
    PENDING_INBOUND: '待入库',
    REJECTED: '检验不合格',
    IN_STOCK: '已入库',
    RETURNED: '已退货'
  }
  return map[status] || status
}
function batchStatusTag(status: string): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'IN_STOCK') return 'success'
  if (status === 'REJECTED') return 'danger'
  if (status === 'RETURNED') return 'info'
  return 'warning'
}

// ---------- 过磅记录 ----------
const weighLoading = ref(false)
const weighs = ref<WeighItem[]>([])
const weighTotal = ref(0)
const weighQuery = reactive({ page: 1, size: 10, keyword: '', status: '' })

async function loadWeighs(page?: number) {
  if (page) weighQuery.page = page
  weighLoading.value = true
  try {
    const result = await fetchWeighbills({
      page: weighQuery.page,
      size: weighQuery.size,
      keyword: weighQuery.keyword || undefined,
      status: weighQuery.status || undefined
    })
    weighs.value = result.list
    weighTotal.value = result.total
  } finally {
    weighLoading.value = false
  }
}
function resetWeighQuery() {
  weighQuery.keyword = ''
  weighQuery.status = ''
  loadWeighs(1)
}

const weighDialogVisible = ref(false)
const weighFormRef = ref<FormInstance>()
const weighForm = reactive({
  vehicleNo: '',
  materialId: undefined as number | undefined,
  supplierId: undefined as number | undefined,
  purchaseOrderId: undefined as number | undefined,
  appointmentId: undefined as number | undefined,
  grossWeight: 0,
  tareWeight: 0,
  netWeight: 0,
  weighedAt: new Date(),
  photoUrl: '',
  remark: ''
})
const weighRules: FormRules = {
  vehicleNo: [{ required: true, message: '请输入车号', trigger: 'blur' }],
  materialId: [{ required: true, message: '请选择材料', trigger: 'change' }],
  supplierId: [{ required: true, message: '请选择供应商', trigger: 'change' }],
  weighedAt: [{ required: true, message: '请选择过磅时间', trigger: 'change' }],
  grossWeight: [{ required: true, message: '请输入毛重', trigger: 'blur' }],
  tareWeight: [{ required: true, message: '请输入皮重', trigger: 'blur' }]
}

watch(
  () => [weighForm.grossWeight, weighForm.tareWeight],
  () => {
    const gross = Number(weighForm.grossWeight || 0)
    const tare = Number(weighForm.tareWeight || 0)
    const net = Math.round((gross - tare) * 1000) / 1000
    weighForm.netWeight = net > 0 ? net : 0
  }
)

async function openWeighCreate() {
  const [materials, suppliers, confirmed, arrived] = await Promise.all([
    fetchMaterialOptions().catch(() => [] as MaterialOption[]),
    fetchSupplierOptions().catch(() => [] as SupplierOption[]),
    fetchPurchaseOrders({ page: 1, size: 100, status: 'CONFIRMED' }).catch(() => ({ list: [] as PurchaseItem[] })),
    fetchPurchaseOrders({ page: 1, size: 100, status: 'ARRIVED' }).catch(() => ({ list: [] as PurchaseItem[] }))
  ])
  materialOptions.value = materials
  supplierOptions.value = suppliers
  const map = new Map<number, PurchaseItem>()
  confirmed.list.forEach((o) => map.set(o.id, o))
  arrived.list.forEach((o) => map.set(o.id, o))
  purchaseOrderOptions.value = [...map.values()]
  appointmentOptions.value = []
  weighForm.vehicleNo = ''
  weighForm.materialId = undefined
  weighForm.supplierId = undefined
  weighForm.purchaseOrderId = undefined
  weighForm.appointmentId = undefined
  weighForm.grossWeight = 0
  weighForm.tareWeight = 0
  weighForm.netWeight = 0
  weighForm.weighedAt = new Date()
  weighForm.photoUrl = ''
  weighForm.remark = ''
  weighDialogVisible.value = true
}

function onMaterialOrSupplierChange() {
  const order = purchaseOrderOptions.value.find((o) => o.id === weighForm.purchaseOrderId)
  if (order && (order.materialId !== weighForm.materialId || order.supplierId !== weighForm.supplierId)) {
    weighForm.purchaseOrderId = undefined
    weighForm.appointmentId = undefined
    appointmentOptions.value = []
  }
}

async function onPurchaseOrderChange(orderId?: number) {
  weighForm.appointmentId = undefined
  appointmentOptions.value = []
  const order = purchaseOrderOptions.value.find((o) => o.id === orderId)
  if (order) {
    weighForm.materialId = order.materialId
    weighForm.supplierId = order.supplierId
    try {
      const result = await fetchAppointments({ page: 1, size: 100, purchaseOrderId: orderId, status: 'PLANNED' })
      appointmentOptions.value = result.list
    } catch {
      appointmentOptions.value = []
    }
  }
}

function onAppointmentChange(appointmentId?: number) {
  const appointment = appointmentOptions.value.find((a) => a.id === appointmentId)
  if (appointment) {
    if (appointment.vehicleNo) weighForm.vehicleNo = appointment.vehicleNo
    if (appointment.materialId) weighForm.materialId = appointment.materialId
    if (appointment.supplierId) weighForm.supplierId = appointment.supplierId
  }
}

async function submitWeigh() {
  if (!weighFormRef.value) return
  const valid = await weighFormRef.value.validate().catch(() => false)
  if (!valid) return
  if (weighForm.grossWeight <= weighForm.tareWeight) {
    ElMessage.warning('毛重必须大于皮重')
    return
  }
  submitting.value = true
  try {
    await createWeighbill({
      vehicleNo: weighForm.vehicleNo.trim(),
      materialId: weighForm.materialId as number,
      supplierId: weighForm.supplierId as number,
      purchaseOrderId: weighForm.purchaseOrderId,
      appointmentId: weighForm.appointmentId,
      grossWeight: weighForm.grossWeight,
      tareWeight: weighForm.tareWeight,
      netWeight: weighForm.netWeight,
      weighedAt: (weighForm.weighedAt as Date).toISOString(),
      photoUrl: weighForm.photoUrl || undefined,
      remark: weighForm.remark || undefined
    })
    ElMessage.success('过磅单已保存')
    weighDialogVisible.value = false
    await loadWeighs()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 进厂检验 ----------
const inspectDialogVisible = ref(false)
const inspectFormRef = ref<FormInstance>()
const inspectTarget = ref<WeighItem | null>(null)
const inspectItemConfigs = ref<InspectionItemConfig[]>([])
const inspectTargetMaterialType = ref<string | undefined>(undefined)
const inspectForm = reactive({
  moistureContent: 0,
  inspectedAt: new Date(),
  conclusion: 'PASS',
  remark: '',
  items: [] as { itemId: number; itemName: string; unit?: string; resultValue: string; qualified: boolean }[]
})
const inspectRules: FormRules = {
  moistureContent: [{ required: true, message: '请输入含水率', trigger: 'blur' }],
  inspectedAt: [{ required: true, message: '请选择检验时间', trigger: 'change' }],
  conclusion: [{ required: true, message: '请选择检验结论', trigger: 'change' }]
}
const inspectItems = computed(() =>
  inspectItemConfigs.value.filter(
    (item) => !item.materialType || !inspectTargetMaterialType.value || item.materialType === inspectTargetMaterialType.value
  )
)

async function openInspect(row: WeighItem) {
  inspectTarget.value = row
  inspectTargetMaterialType.value = undefined
  inspectForm.moistureContent = 0
  inspectForm.inspectedAt = new Date()
  inspectForm.conclusion = 'PASS'
  inspectForm.remark = ''
  inspectForm.items = []
  try {
    const [configs, materials] = await Promise.all([
      fetchInspectionItems('ENABLED'),
      fetchMaterials({ page: 1, size: 100, keyword: row.materialName || '' }).catch(() => ({ list: [] }))
    ])
    inspectItemConfigs.value = configs
    const matched = materials.list.find((m) => m.id === row.materialId)
    inspectTargetMaterialType.value = matched?.materialType
    inspectForm.items = inspectItems.value.map((item) => ({
      itemId: item.id,
      itemName: item.itemName,
      unit: item.unit,
      resultValue: '',
      qualified: true
    }))
  } catch {
    inspectItemConfigs.value = []
    inspectForm.items = []
  }
  inspectDialogVisible.value = true
}

function onQualifiedChange() {
  if (inspectForm.items.some((item) => !item.qualified)) {
    inspectForm.conclusion = 'FAIL'
  }
}

async function submitInspect() {
  if (!inspectFormRef.value || !inspectTarget.value) return
  const valid = await inspectFormRef.value.validate().catch(() => false)
  if (!valid) return
  if (inspectForm.items.length === 0) {
    ElMessage.warning('当前材料未配置快检项目')
    return
  }
  if (inspectForm.items.some((item) => !item.resultValue.trim())) {
    ElMessage.warning('请完整录入快检结果')
    return
  }
  if (inspectForm.conclusion === 'PASS' && inspectForm.items.some((item) => !item.qualified)) {
    ElMessage.warning('存在不合格快检项，检验结论不能为合格')
    return
  }
  submitting.value = true
  try {
    await createInspection({
      weighRecordId: inspectTarget.value.id,
      moistureContent: inspectForm.moistureContent,
      inspectedAt: (inspectForm.inspectedAt as Date).toISOString(),
      conclusion: inspectForm.conclusion,
      remark: inspectForm.remark || undefined,
      items: inspectForm.items.map((item) => ({
        itemId: item.itemId,
        resultValue: item.resultValue.trim(),
        qualified: item.qualified
      }))
    })
    ElMessage.success(
      inspectForm.conclusion === 'PASS' ? '检验合格，已生成待入库批次' : '检验不合格，批次禁止入库，可登记退货'
    )
    inspectDialogVisible.value = false
    await Promise.all([loadWeighs(), loadBatches()])
    if (inspectForm.conclusion === 'PASS') activeTab.value = 'batch'
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 批次与入库 ----------
const batchLoading = ref(false)
const batches = ref<BatchItem[]>([])
const batchTotal = ref(0)
const batchQuery = reactive({ page: 1, size: 10, keyword: '', status: '' })

async function loadBatches(page?: number) {
  if (page) batchQuery.page = page
  batchLoading.value = true
  try {
    const result = await fetchBatches({
      page: batchQuery.page,
      size: batchQuery.size,
      keyword: batchQuery.keyword || undefined,
      status: batchQuery.status || undefined
    })
    batches.value = result.list
    batchTotal.value = result.total
  } finally {
    batchLoading.value = false
  }
}
function resetBatchQuery() {
  batchQuery.keyword = ''
  batchQuery.status = ''
  loadBatches(1)
}

async function onInbound(row: BatchItem) {
  try {
    await ElMessageBox.confirm(
      `确认将批次「${row.batchNo}」入库吗？净重 ${row.netWeight} ${row.materialUnit || ''}，入库后将写入库存余额与入库流水。`,
      '批次入库',
      { type: 'warning' }
    )
    await inboundBatch(row.id)
    ElMessage.success('批次已入库')
    await Promise.all([loadBatches(), loadWeighs()])
  } catch {
    // 取消或失败
  }
}

// ---------- 快检项目配置 ----------
const itemLoading = ref(false)
const inspectionItems = ref<InspectionItemConfig[]>([])
const itemDialogVisible = ref(false)
const itemEditingId = ref<number | null>(null)
const itemFormRef = ref<FormInstance>()
const itemForm = reactive({
  siteId: undefined as number | undefined,
  itemName: '',
  itemCode: '',
  materialType: '',
  unit: '',
  sortOrder: 0,
  status: 'ENABLED',
  remark: ''
})
const itemRules: FormRules = {
  itemName: [{ required: true, message: '请输入项目名称', trigger: 'blur' }]
}

async function loadInspectionItems() {
  itemLoading.value = true
  try {
    inspectionItems.value = await fetchInspectionItems()
  } finally {
    itemLoading.value = false
  }
}
function openItemCreate() {
  itemEditingId.value = null
  itemForm.siteId = undefined
  itemForm.itemName = ''
  itemForm.itemCode = ''
  itemForm.materialType = ''
  itemForm.unit = ''
  itemForm.sortOrder = 0
  itemForm.status = 'ENABLED'
  itemForm.remark = ''
  itemDialogVisible.value = true
}
function openItemEdit(row: InspectionItemConfig) {
  itemEditingId.value = row.id
  itemForm.siteId = row.siteId
  itemForm.itemName = row.itemName
  itemForm.itemCode = row.itemCode || ''
  itemForm.materialType = row.materialType || ''
  itemForm.unit = row.unit || ''
  itemForm.sortOrder = row.sortOrder
  itemForm.status = row.status
  itemForm.remark = row.remark || ''
  itemDialogVisible.value = true
}
async function submitItem() {
  if (!itemFormRef.value) return
  const valid = await itemFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const payload = {
      siteId: itemEditingId.value ? undefined : itemForm.siteId,
      itemName: itemForm.itemName.trim(),
      itemCode: itemForm.itemCode || undefined,
      materialType: itemForm.materialType || undefined,
      unit: itemForm.unit || undefined,
      sortOrder: itemForm.sortOrder,
      status: itemForm.status,
      remark: itemForm.remark || undefined
    }
    if (itemEditingId.value) {
      await updateInspectionItem(itemEditingId.value, payload)
      ElMessage.success('快检项目已更新')
    } else {
      await createInspectionItem(payload)
      ElMessage.success('快检项目已创建')
    }
    itemDialogVisible.value = false
    await loadInspectionItems()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 地磅适配器 ----------
const adapterDialogVisible = ref(false)
const adapters = ref<WeighAdapter[]>([])

async function openAdapterDialog() {
  adapters.value = await fetchWeighAdapters().catch(() => [])
  adapterDialogVisible.value = true
}
async function onTestAdapter(row: WeighAdapter) {
  try {
    await readWeighbridge(row.source, {})
    ElMessage.success('读取成功')
  } catch {
    // 请求拦截器已提示（Q-06 现场联调待做）
  }
}

onMounted(async () => {
  await Promise.all([loadWeighs(), loadBatches(), loadInspectionItems()])
  if (isAdmin.value) {
    fetchOrgOptions('SITE').then((data) => (siteOptions.value = data)).catch(() => undefined)
  }
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 14px;
}
.dialog-tip {
  margin-bottom: 14px;
}
</style>
