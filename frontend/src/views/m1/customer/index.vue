<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <el-tab-pane label="客户档案" name="customer">
          <div class="toolbar">
            <el-input v-model="customerQuery.keyword" placeholder="编码 / 名称 / 联系人" clearable style="width: 220px" @keyup.enter="loadCustomers(1)" />
            <el-select v-model="customerQuery.status" placeholder="全部状态" clearable style="width: 130px">
              <el-option label="启用" value="ENABLED" />
              <el-option label="停用" value="DISABLED" />
            </el-select>
            <el-button type="primary" @click="loadCustomers(1)">查询</el-button>
            <el-button @click="resetCustomerQuery">重置</el-button>
            <span class="spacer" />
            <el-button v-if="auth.hasPerm('m1:customer:create')" type="primary" :icon="Plus" @click="openCustomerCreate">新增客户</el-button>
          </div>
          <el-table v-loading="customerLoading" :data="customers" border stripe>
            <el-table-column prop="code" label="客户编码" min-width="120" />
            <el-table-column prop="name" label="客户名称" min-width="150" />
            <el-table-column prop="contactName" label="联系人" min-width="100">
              <template #default="{ row }">{{ row.contactName || '-' }}</template>
            </el-table-column>
            <el-table-column prop="contactPhone" label="联系电话" min-width="130">
              <template #default="{ row }">{{ row.contactPhone || '-' }}</template>
            </el-table-column>
            <el-table-column prop="settlementMethod" label="结算方式" min-width="130">
              <template #default="{ row }">{{ row.settlementMethod || '-' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="140">
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="100" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m1:customer:update')" link type="primary" @click="openCustomerEdit(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="customerQuery.page"
              v-model:page-size="customerQuery.size"
              :total="customerTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadCustomers()"
              @size-change="loadCustomers(1)"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="工地档案" name="site">
          <div class="toolbar">
            <el-input v-model="siteQuery.keyword" placeholder="编码 / 名称 / 地址 / 联系人" clearable style="width: 220px" @keyup.enter="loadSites(1)" />
            <el-select v-model="siteQuery.customerId" placeholder="全部客户" clearable filterable style="width: 180px">
              <el-option v-for="c in customerOptions" :key="c.id" :label="`${c.name}（${c.code}）`" :value="c.id" />
            </el-select>
            <el-select v-model="siteQuery.status" placeholder="全部状态" clearable style="width: 130px">
              <el-option label="启用" value="ENABLED" />
              <el-option label="停用" value="DISABLED" />
            </el-select>
            <el-button type="primary" @click="loadSites(1)">查询</el-button>
            <el-button @click="resetSiteQuery">重置</el-button>
            <span class="spacer" />
            <el-button v-if="auth.hasPerm('m1:site:create')" type="primary" :icon="Plus" @click="openSiteCreate">新增工地</el-button>
          </div>
          <el-table v-loading="siteLoading" :data="sites" border stripe>
            <el-table-column prop="code" label="工地编码" min-width="120" />
            <el-table-column prop="name" label="工地名称" min-width="150" />
            <el-table-column prop="customerName" label="所属客户" min-width="130" />
            <el-table-column prop="address" label="工地地址" min-width="180">
              <template #default="{ row }">{{ row.address || '-' }}</template>
            </el-table-column>
            <el-table-column prop="contactName" label="联系人" min-width="100">
              <template #default="{ row }">{{ row.contactName || '-' }}</template>
            </el-table-column>
            <el-table-column prop="contactPhone" label="联系电话" min-width="130">
              <template #default="{ row }">{{ row.contactPhone || '-' }}</template>
            </el-table-column>
            <el-table-column prop="pouringConditions" label="浇筑条件" min-width="160" show-overflow-tooltip>
              <template #default="{ row }">{{ row.pouringConditions || '-' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="100" fixed="right">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('m1:site:update')" link type="primary" @click="openSiteEdit(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="siteQuery.page"
              v-model:page-size="siteQuery.size"
              :total="siteTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @current-change="loadSites()"
              @size-change="loadSites(1)"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="customerDialogVisible" :title="editingCustomerId ? '编辑客户' : '新增客户'" width="560px" destroy-on-close>
      <el-form ref="customerFormRef" :model="customerForm" :rules="customerRules" label-width="96px">
        <el-form-item v-if="isAdmin && !editingCustomerId" label="所属站点" prop="siteId">
          <el-select v-model="customerForm.siteId" placeholder="默认首个站点" clearable style="width: 100%">
            <el-option v-for="org in siteOptions" :key="org.id" :label="org.name" :value="org.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="客户编码" prop="code">
          <el-input v-model="customerForm.code" placeholder="如 CUS-001" />
        </el-form-item>
        <el-form-item label="客户名称" prop="name">
          <el-input v-model="customerForm.name" placeholder="请输入客户名称" />
        </el-form-item>
        <el-form-item label="联系人" prop="contactName">
          <el-input v-model="customerForm.contactName" placeholder="联系人姓名" />
        </el-form-item>
        <el-form-item label="联系电话" prop="contactPhone">
          <el-input v-model="customerForm.contactPhone" placeholder="联系电话" />
        </el-form-item>
        <el-form-item label="结算方式" prop="settlementMethod">
          <el-input v-model="customerForm.settlementMethod" placeholder="如 按月对账（结算规则待确认，不做计算）" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="customerForm.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="customerForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="customerDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="customerSubmitting" @click="submitCustomer">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="siteDialogVisible" :title="editingSiteId ? '编辑工地' : '新增工地'" width="580px" destroy-on-close>
      <el-form ref="siteFormRef" :model="siteForm" :rules="siteRules" label-width="96px">
        <el-form-item label="所属客户" prop="customerId">
          <el-select v-model="siteForm.customerId" placeholder="请选择客户" filterable style="width: 100%">
            <el-option v-for="c in customerOptions" :key="c.id" :label="`${c.name}（${c.code}）`" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="工地编码" prop="code">
          <el-input v-model="siteForm.code" placeholder="如 SITE-A-001" />
        </el-form-item>
        <el-form-item label="工地名称" prop="name">
          <el-input v-model="siteForm.name" placeholder="请输入工地名称" />
        </el-form-item>
        <el-form-item label="工地地址" prop="address">
          <el-input v-model="siteForm.address" placeholder="请输入工地地址" />
        </el-form-item>
        <el-form-item label="联系人" prop="contactName">
          <el-input v-model="siteForm.contactName" placeholder="现场联系人" />
        </el-form-item>
        <el-form-item label="联系电话" prop="contactPhone">
          <el-input v-model="siteForm.contactPhone" placeholder="现场联系电话" />
        </el-form-item>
        <el-form-item label="浇筑条件" prop="pouringConditions">
          <el-input v-model="siteForm.pouringConditions" type="textarea" :rows="3" placeholder="如限高、进场时间、夜间施工要求、场地条件等" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="siteForm.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="siteForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="siteDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="siteSubmitting" @click="submitSite">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createConstructionSite,
  createCustomer,
  fetchConstructionSites,
  fetchCustomerOptions,
  fetchCustomers,
  updateConstructionSite,
  updateCustomer,
  type ConstructionSiteItem,
  type CustomerItem,
  type CustomerOption
} from '@/api/m1'
import { fetchOrgOptions, type OrgOption } from '@/api/system'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const isAdmin = computed(() => auth.roles.includes('ADMIN'))
const activeTab = ref('customer')
const customerOptions = ref<CustomerOption[]>([])
const siteOptions = ref<OrgOption[]>([])

const customerLoading = ref(false)
const customers = ref<CustomerItem[]>([])
const customerTotal = ref(0)
const customerQuery = reactive({ page: 1, size: 10, keyword: '', status: '' })

async function loadCustomers(page?: number) {
  if (page) customerQuery.page = page
  customerLoading.value = true
  try {
    const result = await fetchCustomers({
      page: customerQuery.page,
      size: customerQuery.size,
      keyword: customerQuery.keyword || undefined,
      status: customerQuery.status || undefined
    })
    customers.value = result.list
    customerTotal.value = result.total
  } finally {
    customerLoading.value = false
  }
}

function resetCustomerQuery() {
  customerQuery.keyword = ''
  customerQuery.status = ''
  loadCustomers(1)
}

const siteLoading = ref(false)
const sites = ref<ConstructionSiteItem[]>([])
const siteTotal = ref(0)
const siteQuery = reactive({ page: 1, size: 10, keyword: '', customerId: undefined as number | undefined, status: '' })

async function loadSites(page?: number) {
  if (page) siteQuery.page = page
  siteLoading.value = true
  try {
    const result = await fetchConstructionSites({
      page: siteQuery.page,
      size: siteQuery.size,
      keyword: siteQuery.keyword || undefined,
      customerId: siteQuery.customerId,
      status: siteQuery.status || undefined
    })
    sites.value = result.list
    siteTotal.value = result.total
  } finally {
    siteLoading.value = false
  }
}

function resetSiteQuery() {
  siteQuery.keyword = ''
  siteQuery.customerId = undefined
  siteQuery.status = ''
  loadSites(1)
}

async function refreshOptions() {
  customerOptions.value = await fetchCustomerOptions()
}

function onTabChange() {
  refreshOptions()
}

// 客户弹窗
const customerDialogVisible = ref(false)
const editingCustomerId = ref<number | null>(null)
const customerSubmitting = ref(false)
const customerFormRef = ref<FormInstance>()
const customerForm = reactive({
  siteId: undefined as number | undefined,
  code: '',
  name: '',
  contactName: '',
  contactPhone: '',
  settlementMethod: '',
  status: 'ENABLED',
  remark: ''
})
const customerRules: FormRules = {
  code: [{ required: true, message: '请输入客户编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入客户名称', trigger: 'blur' }]
}

function openCustomerCreate() {
  editingCustomerId.value = null
  customerForm.siteId = undefined
  customerForm.code = ''
  customerForm.name = ''
  customerForm.contactName = ''
  customerForm.contactPhone = ''
  customerForm.settlementMethod = ''
  customerForm.status = 'ENABLED'
  customerForm.remark = ''
  customerDialogVisible.value = true
}

function openCustomerEdit(row: CustomerItem) {
  editingCustomerId.value = row.id
  customerForm.siteId = row.siteId
  customerForm.code = row.code
  customerForm.name = row.name
  customerForm.contactName = row.contactName || ''
  customerForm.contactPhone = row.contactPhone || ''
  customerForm.settlementMethod = row.settlementMethod || ''
  customerForm.status = row.status
  customerForm.remark = row.remark || ''
  customerDialogVisible.value = true
}

async function submitCustomer() {
  if (!customerFormRef.value) return
  const valid = await customerFormRef.value.validate().catch(() => false)
  if (!valid) return
  customerSubmitting.value = true
  try {
    const payload = {
      siteId: editingCustomerId.value ? undefined : customerForm.siteId,
      code: customerForm.code.trim(),
      name: customerForm.name.trim(),
      contactName: customerForm.contactName || undefined,
      contactPhone: customerForm.contactPhone || undefined,
      settlementMethod: customerForm.settlementMethod || undefined,
      status: customerForm.status,
      remark: customerForm.remark || undefined
    }
    if (editingCustomerId.value) {
      await updateCustomer(editingCustomerId.value, payload)
      ElMessage.success('保存成功')
    } else {
      await createCustomer(payload)
      ElMessage.success('创建成功')
    }
    customerDialogVisible.value = false
    await Promise.all([loadCustomers(), refreshOptions()])
  } catch {
    // 请求拦截器已提示
  } finally {
    customerSubmitting.value = false
  }
}

// 工地弹窗
const siteDialogVisible = ref(false)
const editingSiteId = ref<number | null>(null)
const siteSubmitting = ref(false)
const siteFormRef = ref<FormInstance>()
const siteForm = reactive({
  customerId: undefined as number | undefined,
  code: '',
  name: '',
  address: '',
  contactName: '',
  contactPhone: '',
  pouringConditions: '',
  status: 'ENABLED',
  remark: ''
})
const siteRules: FormRules = {
  customerId: [{ required: true, message: '请选择所属客户', trigger: 'change' }],
  code: [{ required: true, message: '请输入工地编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入工地名称', trigger: 'blur' }]
}

function openSiteCreate() {
  editingSiteId.value = null
  siteForm.customerId = siteQuery.customerId
  siteForm.code = ''
  siteForm.name = ''
  siteForm.address = ''
  siteForm.contactName = ''
  siteForm.contactPhone = ''
  siteForm.pouringConditions = ''
  siteForm.status = 'ENABLED'
  siteForm.remark = ''
  siteDialogVisible.value = true
}

function openSiteEdit(row: ConstructionSiteItem) {
  editingSiteId.value = row.id
  siteForm.customerId = row.customerId
  siteForm.code = row.code
  siteForm.name = row.name
  siteForm.address = row.address || ''
  siteForm.contactName = row.contactName || ''
  siteForm.contactPhone = row.contactPhone || ''
  siteForm.pouringConditions = row.pouringConditions || ''
  siteForm.status = row.status
  siteForm.remark = row.remark || ''
  siteDialogVisible.value = true
}

async function submitSite() {
  if (!siteFormRef.value) return
  const valid = await siteFormRef.value.validate().catch(() => false)
  if (!valid) return
  siteSubmitting.value = true
  try {
    const payload = {
      customerId: siteForm.customerId,
      code: siteForm.code.trim(),
      name: siteForm.name.trim(),
      address: siteForm.address || undefined,
      contactName: siteForm.contactName || undefined,
      contactPhone: siteForm.contactPhone || undefined,
      pouringConditions: siteForm.pouringConditions || undefined,
      status: siteForm.status,
      remark: siteForm.remark || undefined
    }
    if (editingSiteId.value) {
      await updateConstructionSite(editingSiteId.value, payload)
      ElMessage.success('保存成功')
    } else {
      await createConstructionSite(payload)
      ElMessage.success('创建成功')
    }
    siteDialogVisible.value = false
    await loadSites()
  } catch {
    // 请求拦截器已提示
  } finally {
    siteSubmitting.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadCustomers(), loadSites(), refreshOptions()])
  if (isAdmin.value) {
    fetchOrgOptions('SITE').then((data) => (siteOptions.value = data)).catch(() => undefined)
  }
})
</script>
