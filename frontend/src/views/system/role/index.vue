<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          placeholder="角色编码 / 名称"
          clearable
          style="width: 220px"
          @keyup.enter="loadData"
        />
        <el-button type="primary" @click="loadData">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('system:role:create')" type="primary" :icon="Plus" @click="openCreate">
          新增角色
        </el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="code" label="角色编码" min-width="130" />
        <el-table-column prop="name" label="角色名称" min-width="130" />
        <el-table-column label="数据范围" width="110">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ dataScopeLabel(row.dataScope) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">
              {{ row.status === 'ENABLED' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row }">
            <el-tag :type="row.builtIn ? 'warning' : 'info'" size="small">{{ row.builtIn ? '内置' : '自定义' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="描述" min-width="200">
          <template #default="{ row }">{{ row.description || '-' }}</template>
        </el-table-column>
        <el-table-column label="权限数" width="90">
          <template #default="{ row }">{{ row.code === 'ADMIN' ? '全部' : row.permissionIds?.length || 0 }}</template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="160">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="150">
          <template #default="{ row }">
            <el-button v-if="auth.hasPerm('system:role:update')" link type="primary" @click="openEdit(row)">
              编辑
            </el-button>
            <el-button
              v-if="auth.hasPerm('system:role:delete') && !row.builtIn"
              link
              type="danger"
              @click="onDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑角色' : '新增角色'" width="620px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="角色编码" prop="code">
          <el-input v-model="form.code" :disabled="builtIn" placeholder="如 SITE_MANAGER，大写字母/数字/下划线" />
        </el-form-item>
        <el-form-item label="角色名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入角色名称" />
        </el-form-item>
        <el-form-item label="数据范围" prop="dataScope">
          <el-select v-model="form.dataScope" :disabled="builtIn" style="width: 100%">
            <el-option label="全部数据（ALL）" value="ALL" />
            <el-option label="本站数据（SITE）" value="SITE" />
            <el-option label="仅本人（SELF）" value="SELF" />
          </el-select>
          <div class="form-tip">数据范围用于多站隔离：SITE 仅可访问所属站点数据，SELF 仅可访问本人数据。</div>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status" :disabled="builtIn">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="2" placeholder="请输入角色描述" />
        </el-form-item>
        <el-form-item label="权限配置">
          <div v-if="builtIn" class="form-tip">内置管理员默认拥有全部权限，无需逐项配置。</div>
          <el-tree
            v-else
            ref="treeRef"
            :data="permissionTree"
            show-checkbox
            check-strictly
            node-key="id"
            default-expand-all
            :props="{ label: 'name', children: 'children' }"
            class="permission-tree"
            @check="onTreeCheck"
          >
            <template #default="{ data }">
              <span>
                {{ data.name }}
                <el-tag size="small" type="info" effect="plain" class="perm-tag">
                  {{ data.type === 'MENU' ? '菜单' : '按钮' }}
                </el-tag>
              </span>
            </template>
          </el-tree>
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
import { nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createRole,
  deleteRole,
  fetchPermissionTree,
  fetchRoles,
  updateRole,
  type PermissionNode,
  type RoleItem
} from '@/api/system'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()

interface TreeExpose {
  setCheckedKeys: (keys: number[]) => void
  getCheckedKeys: () => number[]
}

interface CheckInfo {
  checkedKeys: Array<string | number>
}

const loading = ref(false)
const rows = ref<RoleItem[]>([])
const keyword = ref('')
const permissionTree = ref<PermissionNode[]>([])

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const builtIn = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const treeRef = ref<TreeExpose | null>(null)

const form = reactive({
  code: '',
  name: '',
  description: '',
  dataScope: 'SITE',
  status: 'ENABLED'
})

const rules: FormRules = {
  code: [
    { required: true, message: '请输入角色编码', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{2,64}$/, message: '2-64 位字母、数字或下划线', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
  dataScope: [{ required: true, message: '请选择数据范围', trigger: 'change' }]
}

function dataScopeLabel(scope: string): string {
  const map: Record<string, string> = { ALL: '全部数据', SITE: '本站数据', SELF: '仅本人' }
  return map[scope] || scope
}

async function loadData() {
  loading.value = true
  try {
    rows.value = await fetchRoles(keyword.value || undefined)
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  keyword.value = ''
  loadData()
}

function flattenPermissions(nodes: PermissionNode[], parentId: number | undefined, map: Map<number, number | undefined>) {
  for (const node of nodes) {
    map.set(node.id, parentId)
    if (node.children && node.children.length) {
      flattenPermissions(node.children, node.id, map)
    }
  }
}

function collectDescendantIds(node: PermissionNode): number[] {
  const ids: number[] = []
  for (const child of node.children || []) {
    ids.push(child.id)
    ids.push(...collectDescendantIds(child))
  }
  return ids
}

// 勾选子权限时自动勾选父级；取消父级时同步取消其下级，避免产生无法访问的孤立权限
function onTreeCheck(data: PermissionNode, info: CheckInfo) {
  if (!treeRef.value) {
    return
  }
  const checked = info.checkedKeys.map(Number).includes(data.id)
  const keys = new Set<number>(info.checkedKeys.map(Number))
  const parentMap = new Map<number, number | undefined>()
  flattenPermissions(permissionTree.value, undefined, parentMap)
  if (checked) {
    let parent = parentMap.get(data.id)
    while (parent !== undefined) {
      keys.add(parent)
      parent = parentMap.get(parent)
    }
  } else {
    collectDescendantIds(data).forEach((id) => keys.delete(id))
  }
  treeRef.value.setCheckedKeys([...keys])
}

async function ensurePermissionTree() {
  if (permissionTree.value.length === 0) {
    permissionTree.value = await fetchPermissionTree()
  }
}

async function openCreate() {
  editingId.value = null
  builtIn.value = false
  form.code = ''
  form.name = ''
  form.description = ''
  form.dataScope = 'SITE'
  form.status = 'ENABLED'
  await ensurePermissionTree()
  dialogVisible.value = true
  await nextTick()
  treeRef.value?.setCheckedKeys([])
}

async function openEdit(row: RoleItem) {
  editingId.value = row.id
  builtIn.value = row.builtIn
  form.code = row.code
  form.name = row.name
  form.description = row.description || ''
  form.dataScope = row.dataScope
  form.status = row.status
  await ensurePermissionTree()
  dialogVisible.value = true
  await nextTick()
  treeRef.value?.setCheckedKeys(row.permissionIds || [])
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
    const permissionIds = builtIn.value ? undefined : treeRef.value?.getCheckedKeys() || []
    const payload = {
      code: form.code.trim(),
      name: form.name.trim(),
      description: form.description || undefined,
      dataScope: form.dataScope,
      status: form.status,
      permissionIds
    }
    if (editingId.value) {
      await updateRole(editingId.value, payload)
      ElMessage.success('保存成功')
    } else {
      await createRole(payload)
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

async function onDelete(row: RoleItem) {
  try {
    await ElMessageBox.confirm(`确认删除角色「${row.name}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除'
    })
    await deleteRole(row.id)
    ElMessage.success('删除成功')
    await loadData()
  } catch {
    // 取消或请求失败
  }
}

onMounted(loadData)
</script>

<style scoped>
.permission-tree {
  width: 100%;
  max-height: 260px;
  overflow: auto;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  padding: 8px;
}

.perm-tag {
  margin-left: 6px;
}
</style>
