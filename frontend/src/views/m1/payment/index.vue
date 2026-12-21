<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-select v-model="query.customerId" placeholder="全部客户" clearable filterable style="width: 180px" @change="onQueryCustomerChange">
          <el-option v-for="c in customerOptions" :key="c.id" :label="`${c.name}（${c.code}）`" :value="c.id" />
        </el-select>
        <el-select v-model="query.contractId" placeholder="全部合同" clearable filterable style="width: 190px">
          <el-option v-for="c in queryContractOptions" :key="c.id" :label="`${c.contractNo} · ${c.name}`" :value="c.id" />
        </el-select>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="回款开始日期"
          end-placeholder="回款结束日期"
          style="width: 280px"
        />
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m1:payment:create')" type="primary" :icon="Plus" @click="openCreate">新增回款</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="paymentDate" label="回款日期" width="115" />
        <el-table-column prop="customerName" label="客户" min-width="140" />
        <el-table-column prop="contractNo" label="合同" min-width="130">
          <template #default="{ row }">{{ row.contractNo || '-' }}</template>
        </el-table-column>
        <el-table-column prop="orderNo" label="订单" min-width="140">
          <template #default="{ row }">{{ row.orderNo || '-' }}</template>
        </el-table-column>
        <el-table-column prop="amount" label="回款金额(元)" min-width="120" />
        <el-table-column prop="paymentMethod" label="回款方式" min-width="110">
          <template #default="{ row }">{{ row.paymentMethod || '-' }}</template>
        </el-table-column>
        <el-table-column prop="referenceNo" label="凭证号" min-width="130">
          <template #default="{ row }">{{ row.referenceNo || '-' }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="150">
          <template #default="{ row }">{{ row.remark || '-' }}</template>
        </el-table-column>
        <el-table-column label="登记时间" width="170">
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

    <el-dialog v-model="dialogVisible" title="新增回款登记" width="560px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="客户" prop="customerId">
          <el-select v-model="form.customerId" placeholder="请选择客户" filterable style="width: 100%" @change="onFormCustomerChange">
            <el-option v-for="c in customerOptions" :key="c.id" :label="`${c.name}（${c.code}）`" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="合同" prop="contractId">
          <el-select v-model="form.contractId" placeholder="可选，选择关联合同" clearable filterable style="width: 100%">
            <el-option v-for="c in formContractOptions" :key="c.id" :label="`${c.contractNo} · ${c.name}`" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="回款金额" prop="amount">
          <el-input-number v-model="form.amount" :min="0.01" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="回款日期" prop="paymentDate">
          <el-date-picker v-model="form.paymentDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="回款方式" prop="paymentMethod">
          <el-input v-model="form.paymentMethod" placeholder="如 银行转账 / 承兑 / 现金" />
        </el-form-item>
        <el-form-item label="凭证号" prop="referenceNo">
          <el-input v-model="form.referenceNo" placeholder="银行流水号 / 收据号" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createPayment,
  fetchContracts,
  fetchCustomerOptions,
  fetchPayments,
  type ContractItem,
  type CustomerOption,
  type PaymentItem
} from '@/api/m1'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<PaymentItem[]>([])
const total = ref(0)
const customerOptions = ref<CustomerOption[]>([])
const queryContractOptions = ref<ContractItem[]>([])
const dateRange = ref<[string, string] | null>(null)
const query = reactive({
  page: 1,
  size: 10,
  customerId: undefined as number | undefined,
  contractId: undefined as number | undefined
})

async function loadContracts(customerId?: number, target?: typeof queryContractOptions): Promise<ContractItem[]> {
  if (!customerId) {
    if (target) target.value = []
    return []
  }
  const result = await fetchContracts({ page: 1, size: 100, customerId })
  if (target) target.value = result.list
  return result.list
}

async function onQueryCustomerChange(customerId?: number) {
  query.contractId = undefined
  await loadContracts(customerId, queryContractOptions)
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchPayments({
      page: query.page,
      size: query.size,
      customerId: query.customerId,
      contractId: query.contractId,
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
  query.customerId = undefined
  query.contractId = undefined
  dateRange.value = null
  queryContractOptions.value = []
  loadData(1)
}

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const formContractOptions = ref<ContractItem[]>([])
const form = reactive({
  customerId: undefined as number | undefined,
  contractId: undefined as number | undefined,
  amount: 0,
  paymentDate: '',
  paymentMethod: '',
  referenceNo: '',
  remark: ''
})
const rules: FormRules = {
  customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
  amount: [{ required: true, message: '请输入回款金额', trigger: 'blur' }],
  paymentDate: [{ required: true, message: '请选择回款日期', trigger: 'change' }]
}

function openCreate() {
  form.customerId = undefined
  form.contractId = undefined
  form.amount = 0
  form.paymentDate = ''
  form.paymentMethod = ''
  form.referenceNo = ''
  form.remark = ''
  formContractOptions.value = []
  dialogVisible.value = true
}

async function onFormCustomerChange(customerId?: number) {
  form.contractId = undefined
  await loadContracts(customerId, formContractOptions)
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await createPayment({
      customerId: form.customerId,
      contractId: form.contractId,
      amount: form.amount,
      paymentDate: form.paymentDate,
      paymentMethod: form.paymentMethod || undefined,
      referenceNo: form.referenceNo || undefined,
      remark: form.remark || undefined
    })
    ElMessage.success('回款登记成功')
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
    fetchCustomerOptions().then((data) => (customerOptions.value = data)).catch(() => undefined)
  ])
})
</script>
