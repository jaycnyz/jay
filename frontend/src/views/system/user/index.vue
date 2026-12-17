<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input
          v-model="query.keyword"
          placeholder="用户名 / 姓名 / 手机号"
          clearable
          style="width: 220px"
          @keyup.enter="loadData(1)"
        />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
          <el-option label="启用" value="ENABLED" />
          <el-option label="停用" value="DISABLED" />
        </el-select>
        <el-select v-model="query.orgId" placeholder="所属组织" clearable style="width: 200px">
          <el-option v-for="org in orgOptions" :key="org.id" :label="`${org.name}（${org.code}）`" :value="org.id" />
        </el-select>
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('system:user:create')" type="primary" :icon="Plus" @click="openCreate">
          新增用户
        </el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="username" label="用户名" min-width="110" />
        <el-table-column prop="realName" label="姓名" min-width="100" />
        <el-table-column prop="phone" label="手机号" min-width="120">
          <template #default="{ row }">{{ row.phone || '-' }}</template>
        </el-table-column>
        <el-table-column prop="email" label="邮箱" min-width="160">
          <template #default="{ row }">{{ row.email || '-' }}</template>
        </el-table-column>
        <el-table-column prop="orgName" label="所属组织" min-width="120">
          <template #default="{ row }">{{ row.orgName || '-' }}</template>
        </el-table-column>
        <el-table-column prop="siteName" label="所属站点" min-width="120">
          <template #default="{ row }">{{ row.siteName || '-' }}</template>
        </el-table-column>
        <el-table-column label="角色" min-width="150">
          <template #default="{ row }">
            <el-tag v-for="role in row.roles" :key="role.id" size="small" class="tag-gap">{{ role.name }}</el-tag>
            <span v-if="!row.roles || row.roles.length === 0">-</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">
              {{ row.status === 'ENABLED' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最后登录" min-width="160">
          <template #default="{ row }">{{ formatTime(row.lastLoginAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="290">
          <template #default="{ row }">
            <el-button v-if="auth.hasPerm('system:user:update')" link type="primary" @click="openEdit(row)">
              编辑
            </el-button>
            <el-button v-if="auth.hasPerm('system:user:reset')" link type="primary" @click="onResetPassword(row)">
              重置密码
            </el-button>
            <el-button
              v-if="auth.hasPerm('system:user:update') && row.username !== 'admin'"
              link
              :type="row.status === 'ENABLED' ? 'warning' : 'success'"
              @click="onToggleStatus(row)"
            >
              {{ row.status === 'ENABLED' ? '停用' : '启用' }}
            </el-button>
            <el-button
              v-if="auth.hasPerm('system:user:delete') && row.username !== 'admin'"
              link
              type="danger"
              @click="onDelete(row)"
            >
              删除
            </el-button>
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

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑用户' : '新增用户'" width="560px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="!!editingId" placeholder="3-32 位字母、数字、下划线等" />
        </el-form-item>
        <el-form-item v-if="!editingId" label="初始密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="8-64 位" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" placeholder="请输入真实姓名" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" placeholder="请输入手机号" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="所属组织" prop="orgId">
          <el-select v-model="form.orgId" placeholder="请选择组织" style="width: 100%">
            <el-option
              v-for="org in orgOptions"
              :key="org.id"
              :label="`${org.name}（${orgName(org.orgType)}）`"
              :value="org.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="所属站点" prop="siteId">
          <el-select v-model="form.siteId" placeholder="集团级用户可不选" clearable style="width: 100%">
            <el-option v-for="site in siteOptions" :key="site.id" :label="site.name" :value="site.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="角色" prop="roleIds">
          <el-select v-model="form.roleIds" multiple placeholder="请选择角色" style="width: 100%">
            <el-option v-for="role in roleOptions" :key="role.id" :label="`${role.name}（${role.code}）`" :value="role.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="onSubmit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createUser,
  deleteUser,
  fetchOrgOptions,
  fetchRoleOptions,
  fetchUsers,
  resetUserPassword,
  updateUser,
  updateUserStatus,
  type OrgOption,
  type RoleBrief,
  type UserItem
} from '@/api/system'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()

const loading = ref(false)
const rows = ref<UserItem[]>([])
const total = ref(0)
const orgOptions = ref<OrgOption[]>([])
const roleOptions = ref<RoleBrief[]>([])
const query = reactive({
  page: 1,
  size: 10,
  keyword: '',
  status: '',
  orgId: undefined as number | undefined
})

const siteOptions = computed(() => orgOptions.value.filter((o) => o.orgType === 'SITE'))

function orgName(type: string): string {
  const map: Record<string, string> = { GROUP: '集团', SITE: '站点', DEPARTMENT: '部门' }
  return map[type] || type
}

async function loadData(page?: number) {
  if (page) {
    query.page = page
  }
  loading.value = true
  try {
    const result = await fetchUsers({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      status: query.status || undefined,
      orgId: query.orgId
    })
    rows.value = result.list
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.status = ''
  query.orgId = undefined
  loadData(1)
}

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  username: '',
  password: '',
  realName: '',
  phone: '',
  email: '',
  orgId: undefined as number | undefined,
  siteId: undefined as number | undefined,
  roleIds: [] as number[]
})

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_.-]{3,32}$/, message: '3-32 位字母、数字、下划线、点或短横线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 8, max: 64, message: '密码长度需为 8-64 位', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  orgId: [{ required: true, message: '请选择所属组织', trigger: 'change' }]
}

function resetForm() {
  form.username = ''
  form.password = ''
  form.realName = ''
  form.phone = ''
  form.email = ''
  form.orgId = undefined
  form.siteId = undefined
  form.roleIds = []
}

function openCreate() {
  editingId.value = null
  resetForm()
  dialogVisible.value = true
}

function openEdit(row: UserItem) {
  editingId.value = row.id
  form.username = row.username
  form.password = ''
  form.realName = row.realName
  form.phone = row.phone || ''
  form.email = row.email || ''
  form.orgId = row.orgId
  form.siteId = row.siteId
  form.roleIds = [...(row.roleIds || [])]
  dialogVisible.value = true
}

async function onSubmit() {
  if (!formRef.value) {
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  submitting.value = true
  try {
    if (editingId.value) {
      await updateUser(editingId.value, {
        realName: form.realName,
        phone: form.phone || undefined,
        email: form.email || undefined,
        orgId: form.orgId,
        siteId: form.siteId,
        roleIds: form.roleIds
      })
      ElMessage.success('保存成功')
    } else {
      await createUser({
        username: form.username,
        password: form.password,
        realName: form.realName,
        phone: form.phone || undefined,
        email: form.email || undefined,
        orgId: form.orgId,
        siteId: form.siteId,
        roleIds: form.roleIds
      })
      ElMessage.success('创建成功')
    }
    dialogVisible.value = false
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onResetPassword(row: UserItem) {
  try {
    const result = await ElMessageBox.prompt(`为用户「${row.username}」设置新密码（8-64 位）`, '重置密码', {
      inputType: 'password',
      inputPattern: /^.{8,64}$/,
      inputErrorMessage: '密码长度需为 8-64 位',
      confirmButtonText: '确认重置',
      cancelButtonText: '取消'
    })
    await resetUserPassword(row.id, result.value)
    ElMessage.success('密码已重置')
  } catch {
    // 取消或请求失败
  }
}

async function onToggleStatus(row: UserItem) {
  const targetStatus = row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  const actionText = targetStatus === 'DISABLED' ? '停用' : '启用'
  try {
    await ElMessageBox.confirm(`确认${actionText}用户「${row.username}」吗？`, '提示', { type: 'warning' })
    await updateUserStatus(row.id, targetStatus)
    ElMessage.success(`${actionText}成功`)
    await loadData()
  } catch {
    // 取消或请求失败
  }
}

async function onDelete(row: UserItem) {
  try {
    await ElMessageBox.confirm(`确认删除用户「${row.username}」吗？删除后不可恢复。`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除'
    })
    await deleteUser(row.id)
    ElMessage.success('删除成功')
    if (rows.value.length === 1 && query.page > 1) {
      query.page -= 1
    }
    await loadData()
  } catch {
    // 取消或请求失败
  }
}

onMounted(async () => {
  await Promise.all([loadData(), fetchOrgOptions().then((data) => (orgOptions.value = data)), fetchRoleOptions().then((data) => (roleOptions.value = data))])
})
</script>

<style scoped>
.tag-gap {
  margin-right: 4px;
  margin-bottom: 2px;
}
</style>
