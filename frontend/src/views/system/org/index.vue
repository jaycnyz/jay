<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <span class="form-tip">组织按「集团 → 站点 → 部门」建模，站点维度用于多站数据隔离预留。</span>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('system:org:create')" type="primary" :icon="Plus" @click="openCreate(null)">
          新增组织
        </el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="tree"
        row-key="id"
        border
        default-expand-all
        :tree-props="{ children: 'children' }"
      >
        <el-table-column prop="name" label="组织名称" min-width="200" />
        <el-table-column prop="code" label="组织编码" min-width="150" />
        <el-table-column label="类型" width="100">
          <template #default="{ row }">
            <el-tag :type="orgTypeTag(row.orgType)" size="small">{{ orgTypeLabel(row.orgType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="80" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">
              {{ row.status === 'ENABLED' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="180">
          <template #default="{ row }">{{ row.remark || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="210">
          <template #default="{ row }">
            <el-button v-if="auth.hasPerm('system:org:create')" link type="primary" @click="openCreate(row)">
              新增下级
            </el-button>
            <el-button v-if="auth.hasPerm('system:org:update')" link type="primary" @click="openEdit(row)">
              编辑
            </el-button>
            <el-button v-if="auth.hasPerm('system:org:delete')" link type="danger" @click="onDelete(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑组织' : '新增组织'" width="540px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="上级组织" prop="parentId">
          <el-select v-model="form.parentId" placeholder="不选则为根组织" clearable style="width: 100%">
            <el-option
              v-for="org in orgOptions"
              :key="org.id"
              :label="`${org.name}（${orgTypeLabel(org.orgType)}）`"
              :value="org.id"
              :disabled="org.id === editingId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="组织编码" prop="code">
          <el-input v-model="form.code" placeholder="如 SITE-002" />
        </el-form-item>
        <el-form-item label="组织名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入组织名称" />
        </el-form-item>
        <el-form-item label="组织类型" prop="orgType">
          <el-select v-model="form.orgType" style="width: 100%">
            <el-option label="集团" value="GROUP" />
            <el-option label="站点" value="SITE" />
            <el-option label="部门" value="DEPARTMENT" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="可选" />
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
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createOrg,
  deleteOrg,
  fetchOrgOptions,
  fetchOrgTree,
  updateOrg,
  type OrgNode,
  type OrgOption
} from '@/api/system'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

const loading = ref(false)
const tree = ref<OrgNode[]>([])
const orgOptions = ref<OrgOption[]>([])

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  parentId: undefined as number | undefined,
  code: '',
  name: '',
  orgType: 'DEPARTMENT',
  sortOrder: 0,
  status: 'ENABLED',
  remark: ''
})

const rules: FormRules = {
  code: [{ required: true, message: '请输入组织编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入组织名称', trigger: 'blur' }],
  orgType: [{ required: true, message: '请选择组织类型', trigger: 'change' }]
}

function orgTypeLabel(type: string): string {
  const map: Record<string, string> = { GROUP: '集团', SITE: '站点', DEPARTMENT: '部门' }
  return map[type] || type
}

function orgTypeTag(type: string): 'primary' | 'success' | 'warning' | 'info' | 'danger' {
  if (type === 'GROUP') return 'primary'
  if (type === 'SITE') return 'success'
  return 'info'
}

async function loadData() {
  loading.value = true
  try {
    const [treeData, options] = await Promise.all([fetchOrgTree(), fetchOrgOptions()])
    tree.value = treeData
    orgOptions.value = options
  } finally {
    loading.value = false
  }
}

function openCreate(parent: OrgNode | null) {
  editingId.value = null
  form.parentId = parent ? parent.id : undefined
  form.code = ''
  form.name = ''
  form.orgType = 'DEPARTMENT'
  form.sortOrder = 0
  form.status = 'ENABLED'
  form.remark = ''
  dialogVisible.value = true
}

function openEdit(row: OrgNode) {
  editingId.value = row.id
  form.parentId = row.parentId
  form.code = row.code
  form.name = row.name
  form.orgType = row.orgType
  form.sortOrder = row.sortOrder
  form.status = row.status
  form.remark = row.remark || ''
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
    const payload = {
      parentId: form.parentId,
      code: form.code.trim(),
      name: form.name.trim(),
      orgType: form.orgType,
      sortOrder: form.sortOrder,
      status: form.status,
      remark: form.remark || undefined
    }
    if (editingId.value) {
      await updateOrg(editingId.value, payload)
      ElMessage.success('保存成功')
    } else {
      await createOrg(payload)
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

async function onDelete(row: OrgNode) {
  try {
    await ElMessageBox.confirm(`确认删除组织「${row.name}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除'
    })
    await deleteOrg(row.id)
    ElMessage.success('删除成功')
    await loadData()
  } catch {
    // 取消或请求失败
  }
}

onMounted(loadData)
</script>
