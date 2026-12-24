<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="采购订单" name="purchase">
          <el-alert type="info" :closable="false" class="rule-tip"
            title="采购订单状态流转：草稿 → 已下单 → 已到货（过磅触发）→ 已完成（入库触发）；采购单价属于价格类字段，新增/编辑/状态流转均进入操作审计。" />
          <div class="toolbar">
            <el-input v-model="purchaseQuery.keyword" placeholder="采购单号" clearable style="width: 190px" @keyup.enter="loadPurchases(1)" />
            <el-select v-model="purchaseQuery.status" placeholder="全部状态" clearable style="width: 130px">
              <el-option v-for="s in purchaseStatuses" :key="s.value" :label="s.label" :value="s.value" />
            </el-select>
            <el-button type="primary" @click="loadPurchases(1)">查询</el-button>
            <el-button @click="resetPurchaseQuery">重置</el-button>
            <span class="spacer" />
            <el-button v-if="auth.hasPerm('m4:purchase:create')" type="primary" :icon="Plus" @click="openPurchaseCreate">新增采购订单</el-button>
          </div>
          <el-table v-loading="purchaseLoading" :data="purchases" border stripe>
            <el-table-column prop="orderNo" label="采购单号" min-width="140" />
            <el-table-column prop="supplierName" label="供应商" min-width="130" />
            <el-table-column prop="materialName" label="材料" min-width="110" />
            <el-table-column label="数量" width="110">
              <template #default="{ row }">{{ row.quantity }} {{ row.materialUnit || '' }}</template>
            </el-table-column>
            <el-table-column label="单价(元)" width="100">
              <template #default="{ row }">{{ row.unitPrice }}</template>
            </el-table-column>
            <el-table-column prop="orderDate" label="下单日期" width="110" />
            <el-table-column label="期望到货" width="110">
              <template #default="{ row }">{{ row.expectedDate || '-' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="95">
              <template #default="{ row }">
                <el-tag :type="purchaseStatusTag(row.status)" size="small">{{ purchaseStatusLabel(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="120">
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m4:purchase:update') && row.status === 'DRAFT'" link type="primary" @click="openPurchaseEdit(row)">编辑</el-button>
                <el-button v-if="auth.hasPerm('m4:purchase:status') && row.status === 'DRAFT'" link type="success" @click="onConfirmPurchase(row)">下单确认</el-button>
                <el-button v-if="auth.hasPerm('m4:appointment:create') && row.status === 'CONFIRMED'" link type="primary" @click="openAppointmentCreate(row)">到货预约</el-button>
                <el-button v-if="auth.hasPerm('m4:purchase:status') && row.status === 'ARRIVED'" link type="success" @click="onCompletePurchase(row)">完成</el-button>
                <el-button v-if="auth.hasPerm('m4:purchase:status') && (row.status === 'DRAFT' || row.status === 'CONFIRMED')" link type="danger" @click="onCancelPurchase(row)">取消</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="purchaseQuery.page"
              v-model:page-size="purchaseQuery.size"
              :total="purchaseTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadPurchases()"
              @size-change="loadPurchases(1)"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="到货预约" name="appointment">
          <div class="toolbar">
            <el-select v-model="appointmentQuery.status" placeholder="全部状态" clearable style="width: 140px">
              <el-option label="待预约到货" value="PLANNED" />
              <el-option label="已到货" value="ARRIVED" />
              <el-option label="已取消" value="CANCELLED" />
            </el-select>
            <el-button type="primary" @click="loadAppointments(1)">查询</el-button>
            <el-button @click="resetAppointmentQuery">重置</el-button>
            <span class="spacer" />
            <el-button v-if="auth.hasPerm('m4:appointment:create')" type="primary" :icon="Plus" @click="openAppointmentCreate()">新增到货预约</el-button>
          </div>
          <el-table v-loading="appointmentLoading" :data="appointments" border stripe>
            <el-table-column prop="appointmentNo" label="预约单号" min-width="140" />
            <el-table-column prop="orderNo" label="采购单号" min-width="130" />
            <el-table-column prop="supplierName" label="供应商" min-width="120" />
            <el-table-column prop="materialName" label="材料" min-width="100" />
            <el-table-column label="预约到货时间" min-width="160">
              <template #default="{ row }">{{ formatTime(row.appointmentTime) }}</template>
            </el-table-column>
            <el-table-column prop="vehicleNo" label="车号" width="100">
              <template #default="{ row }">{{ row.vehicleNo || '-' }}</template>
            </el-table-column>
            <el-table-column prop="driverName" label="司机" width="90">
              <template #default="{ row }">{{ row.driverName || '-' }}</template>
            </el-table-column>
            <el-table-column prop="driverPhone" label="司机电话" width="120">
              <template #default="{ row }">{{ row.driverPhone || '-' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="105">
              <template #default="{ row }">
                <el-tag :type="appointmentStatusTag(row.status)" size="small">{{ appointmentStatusLabel(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m4:appointment:create') && row.status === 'PLANNED'" link type="danger" @click="onCancelAppointment(row)">取消</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="appointmentQuery.page"
              v-model:page-size="appointmentQuery.size"
              :total="appointmentTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadAppointments()"
              @size-change="loadAppointments(1)"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="purchaseDialogVisible" :title="purchaseEditingId ? '编辑采购订单' : '新增采购订单'" width="580px" destroy-on-close>
      <el-form ref="purchaseFormRef" :model="purchaseForm" :rules="purchaseRules" label-width="100px">
        <el-form-item label="供应商" prop="supplierId">
          <el-select v-model="purchaseForm.supplierId" filterable placeholder="请选择供应商" style="width: 100%">
            <el-option v-for="s in supplierOptions" :key="s.id" :label="`${s.name}（${s.code}）`" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="材料" prop="materialId">
          <el-select v-model="purchaseForm.materialId" filterable placeholder="请选择材料档案" style="width: 100%">
            <el-option v-for="m in materialOptions" :key="m.id" :label="`${m.materialName}（${m.unit}）`" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="采购数量" prop="quantity">
              <el-input-number v-model="purchaseForm.quantity" :min="0.001" :precision="3" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="采购单价" prop="unitPrice">
              <el-input-number v-model="purchaseForm.unitPrice" :min="0" :precision="2" style="width: 100%" />
              <span class="form-tip">元 / 材料档案单位</span>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="下单日期" prop="orderDate">
              <el-date-picker v-model="purchaseForm.orderDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="期望到货" prop="expectedDate">
              <el-date-picker v-model="purchaseForm.expectedDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="purchaseForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="purchaseDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitPurchase">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="appointmentDialogVisible" title="新增到货预约" width="560px" destroy-on-close>
      <el-form ref="appointmentFormRef" :model="appointmentForm" :rules="appointmentRules" label-width="105px">
        <el-form-item label="采购订单" prop="purchaseOrderId">
          <el-select v-model="appointmentForm.purchaseOrderId" filterable placeholder="请选择已下单确认的采购订单" style="width: 100%">
            <el-option v-for="o in confirmedOrders" :key="o.id"
              :label="`${o.orderNo} · ${o.supplierName || ''} / ${o.materialName || ''} · ${o.quantity}${o.materialUnit || ''}`"
              :value="o.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="预约到货时间" prop="appointmentTime">
          <el-date-picker v-model="appointmentForm.appointmentTime" type="datetime" placeholder="选择到货时间" style="width: 100%" />
        </el-form-item>
        <el-form-item label="车号" prop="vehicleNo">
          <el-input v-model="appointmentForm.vehicleNo" placeholder="如 京A12345" />
        </el-form-item>
        <el-form-item label="司机姓名" prop="driverName">
          <el-input v-model="appointmentForm.driverName" />
        </el-form-item>
        <el-form-item label="司机电话" prop="driverPhone">
          <el-input v-model="appointmentForm.driverPhone" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="appointmentForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="appointmentDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitAppointment">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  cancelAppointment,
  cancelPurchaseOrder,
  completePurchaseOrder,
  confirmPurchaseOrder,
  createAppointment,
  createPurchaseOrder,
  fetchAppointments,
  fetchMaterialOptions,
  fetchPurchaseOrders,
  fetchSupplierOptions,
  updatePurchaseOrder,
  type AppointmentItem,
  type MaterialOption,
  type PurchaseItem,
  type SupplierOption
} from '@/api/m4'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const activeTab = ref('purchase')
const submitting = ref(false)
const supplierOptions = ref<SupplierOption[]>([])
const materialOptions = ref<MaterialOption[]>([])
const confirmedOrders = ref<PurchaseItem[]>([])

const purchaseStatuses = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已下单', value: 'CONFIRMED' },
  { label: '已到货', value: 'ARRIVED' },
  { label: '已完成', value: 'COMPLETED' },
  { label: '已取消', value: 'CANCELLED' }
]
function purchaseStatusLabel(status: string): string {
  return purchaseStatuses.find((s) => s.value === status)?.label || status
}
function purchaseStatusTag(status: string): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'COMPLETED') return 'success'
  if (status === 'ARRIVED') return 'primary'
  if (status === 'CONFIRMED') return 'warning'
  if (status === 'CANCELLED') return 'danger'
  return 'info'
}

const appointmentStatuses = [
  { label: '待预约到货', value: 'PLANNED' },
  { label: '已到货', value: 'ARRIVED' },
  { label: '已取消', value: 'CANCELLED' }
]
function appointmentStatusLabel(status: string): string {
  return appointmentStatuses.find((s) => s.value === status)?.label || status
}
function appointmentStatusTag(status: string): 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'ARRIVED') return 'success'
  if (status === 'CANCELLED') return 'danger'
  return 'warning'
}

// ---------- 采购订单 ----------
const purchaseLoading = ref(false)
const purchases = ref<PurchaseItem[]>([])
const purchaseTotal = ref(0)
const purchaseQuery = reactive({ page: 1, size: 10, keyword: '', status: '' })

async function loadPurchases(page?: number) {
  if (page) purchaseQuery.page = page
  purchaseLoading.value = true
  try {
    const result = await fetchPurchaseOrders({
      page: purchaseQuery.page,
      size: purchaseQuery.size,
      keyword: purchaseQuery.keyword || undefined,
      status: purchaseQuery.status || undefined
    })
    purchases.value = result.list
    purchaseTotal.value = result.total
  } finally {
    purchaseLoading.value = false
  }
}
function resetPurchaseQuery() {
  purchaseQuery.keyword = ''
  purchaseQuery.status = ''
  loadPurchases(1)
}

async function loadOptions() {
  const [suppliers, materials] = await Promise.all([
    fetchSupplierOptions().catch(() => [] as SupplierOption[]),
    fetchMaterialOptions().catch(() => [] as MaterialOption[])
  ])
  supplierOptions.value = suppliers
  materialOptions.value = materials
}

const purchaseDialogVisible = ref(false)
const purchaseEditingId = ref<number | null>(null)
const purchaseFormRef = ref<FormInstance>()
const purchaseForm = reactive({
  supplierId: undefined as number | undefined,
  materialId: undefined as number | undefined,
  quantity: 0,
  unitPrice: 0,
  orderDate: '',
  expectedDate: '',
  remark: ''
})
const purchaseRules: FormRules = {
  supplierId: [{ required: true, message: '请选择供应商', trigger: 'change' }],
  materialId: [{ required: true, message: '请选择材料', trigger: 'change' }],
  quantity: [{ required: true, message: '请输入采购数量', trigger: 'blur' }],
  unitPrice: [{ required: true, message: '请输入采购单价', trigger: 'blur' }],
  orderDate: [{ required: true, message: '请选择下单日期', trigger: 'change' }]
}

async function openPurchaseCreate() {
  purchaseEditingId.value = null
  await loadOptions()
  const today = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  purchaseForm.supplierId = undefined
  purchaseForm.materialId = undefined
  purchaseForm.quantity = 0
  purchaseForm.unitPrice = 0
  purchaseForm.orderDate = `${today.getFullYear()}-${pad(today.getMonth() + 1)}-${pad(today.getDate())}`
  purchaseForm.expectedDate = ''
  purchaseForm.remark = ''
  purchaseDialogVisible.value = true
}
async function openPurchaseEdit(row: PurchaseItem) {
  purchaseEditingId.value = row.id
  await loadOptions()
  purchaseForm.supplierId = row.supplierId
  purchaseForm.materialId = row.materialId
  purchaseForm.quantity = row.quantity
  purchaseForm.unitPrice = row.unitPrice
  purchaseForm.orderDate = row.orderDate
  purchaseForm.expectedDate = row.expectedDate || ''
  purchaseForm.remark = row.remark || ''
  purchaseDialogVisible.value = true
}
async function submitPurchase() {
  if (!purchaseFormRef.value) return
  const valid = await purchaseFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const payload = {
      supplierId: purchaseForm.supplierId as number,
      materialId: purchaseForm.materialId as number,
      quantity: purchaseForm.quantity,
      unitPrice: purchaseForm.unitPrice,
      orderDate: purchaseForm.orderDate,
      expectedDate: purchaseForm.expectedDate || undefined,
      remark: purchaseForm.remark || undefined
    }
    if (purchaseEditingId.value) {
      await updatePurchaseOrder(purchaseEditingId.value, payload)
      ElMessage.success('采购订单已更新')
    } else {
      await createPurchaseOrder(payload)
      ElMessage.success('采购订单已创建')
    }
    purchaseDialogVisible.value = false
    await loadPurchases()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onConfirmPurchase(row: PurchaseItem) {
  try {
    await ElMessageBox.confirm(`确认将采购订单「${row.orderNo}」下单确认吗？`, '采购订单状态流转', { type: 'warning' })
    await confirmPurchaseOrder(row.id)
    ElMessage.success('已下单确认')
    await loadPurchases()
  } catch {
    // 取消或失败
  }
}
async function onCompletePurchase(row: PurchaseItem) {
  try {
    await ElMessageBox.confirm(`确认将采购订单「${row.orderNo}」标记完成吗？`, '采购订单状态流转', { type: 'warning' })
    await completePurchaseOrder(row.id)
    ElMessage.success('采购订单已完成')
    await loadPurchases()
  } catch {
    // 取消或失败
  }
}
async function onCancelPurchase(row: PurchaseItem) {
  try {
    await ElMessageBox.confirm(`确认取消采购订单「${row.orderNo}」吗？`, '取消采购订单', { type: 'warning' })
    await cancelPurchaseOrder(row.id)
    ElMessage.success('采购订单已取消')
    await loadPurchases()
  } catch {
    // 取消或失败
  }
}

// ---------- 到货预约 ----------
const appointmentLoading = ref(false)
const appointments = ref<AppointmentItem[]>([])
const appointmentTotal = ref(0)
const appointmentQuery = reactive({ page: 1, size: 10, status: '' })

async function loadAppointments(page?: number) {
  if (page) appointmentQuery.page = page
  appointmentLoading.value = true
  try {
    const result = await fetchAppointments({
      page: appointmentQuery.page,
      size: appointmentQuery.size,
      status: appointmentQuery.status || undefined
    })
    appointments.value = result.list
    appointmentTotal.value = result.total
  } finally {
    appointmentLoading.value = false
  }
}
function resetAppointmentQuery() {
  appointmentQuery.status = ''
  loadAppointments(1)
}

const appointmentDialogVisible = ref(false)
const appointmentFormRef = ref<FormInstance>()
const appointmentForm = reactive({
  purchaseOrderId: undefined as number | undefined,
  appointmentTime: null as Date | null,
  vehicleNo: '',
  driverName: '',
  driverPhone: '',
  remark: ''
})
const appointmentRules: FormRules = {
  purchaseOrderId: [{ required: true, message: '请选择采购订单', trigger: 'change' }],
  appointmentTime: [{ required: true, message: '请选择预约到货时间', trigger: 'change' }]
}

async function openAppointmentCreate(order?: PurchaseItem) {
  const result = await fetchPurchaseOrders({ page: 1, size: 100, status: 'CONFIRMED' })
  const list = result.list.slice()
  if (order && !list.some((o) => o.id === order.id)) {
    list.unshift(order)
  }
  confirmedOrders.value = list
  appointmentForm.purchaseOrderId = order ? order.id : undefined
  appointmentForm.appointmentTime = new Date()
  appointmentForm.vehicleNo = ''
  appointmentForm.driverName = ''
  appointmentForm.driverPhone = ''
  appointmentForm.remark = ''
  appointmentDialogVisible.value = true
}

async function submitAppointment() {
  if (!appointmentFormRef.value) return
  const valid = await appointmentFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await createAppointment({
      purchaseOrderId: appointmentForm.purchaseOrderId as number,
      appointmentTime: (appointmentForm.appointmentTime as Date).toISOString(),
      vehicleNo: appointmentForm.vehicleNo || undefined,
      driverName: appointmentForm.driverName || undefined,
      driverPhone: appointmentForm.driverPhone || undefined,
      remark: appointmentForm.remark || undefined
    })
    ElMessage.success('到货预约已创建')
    appointmentDialogVisible.value = false
    activeTab.value = 'appointment'
    await Promise.all([loadAppointments(), loadPurchases()])
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onCancelAppointment(row: AppointmentItem) {
  try {
    await ElMessageBox.confirm(`确认取消到货预约「${row.appointmentNo}」吗？`, '取消到货预约', { type: 'warning' })
    await cancelAppointment(row.id)
    ElMessage.success('到货预约已取消')
    await loadAppointments()
  } catch {
    // 取消或失败
  }
}

onMounted(async () => {
  await Promise.all([loadPurchases(), loadAppointments()])
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 14px;
}
</style>
