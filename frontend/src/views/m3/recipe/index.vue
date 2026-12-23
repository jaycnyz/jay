<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="配方编码 / 名称" clearable style="width: 190px" @keyup.enter="loadData(1)" />
        <el-input v-model="query.strengthGrade" placeholder="强度等级" clearable style="width: 110px" />
        <el-input v-model="query.slump" placeholder="坍落度" clearable style="width: 120px" />
        <el-input v-model="query.impermeabilityGrade" placeholder="抗渗等级" clearable style="width: 110px" />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px">
          <el-option label="启用" value="ENABLED" />
          <el-option label="停用" value="DISABLED" />
        </el-select>
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m3:recipe:create')" type="primary" :icon="Plus" @click="openCreate">新增配方</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="code" label="配方编码" min-width="130" />
        <el-table-column prop="name" label="配方名称" min-width="150" />
        <el-table-column prop="strengthGrade" label="强度等级" width="95" />
        <el-table-column prop="slump" label="坍落度" width="110">
          <template #default="{ row }">{{ row.slump || '-' }}</template>
        </el-table-column>
        <el-table-column prop="impermeabilityGrade" label="抗渗等级" width="95">
          <template #default="{ row }">{{ row.impermeabilityGrade || '-' }}</template>
        </el-table-column>
        <el-table-column label="最新版本" width="125">
          <template #default="{ row }">
            <template v-if="row.latestVersionNo">
              V{{ row.latestVersionNo }}
              <el-tag :type="versionTag(row.latestVersionStatus)" size="small">{{ versionLabel(row.latestVersionStatus) }}</el-tag>
            </template>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column label="生效版本" width="100">
          <template #default="{ row }">{{ row.effectiveVersionNo ? `V${row.effectiveVersionNo}` : '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="85">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="usageScenario" label="使用场景" min-width="130">
          <template #default="{ row }">{{ row.usageScenario || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
            <el-button v-if="auth.hasPerm('m3:recipe:update')" link type="primary" @click="openEditRecipe(row)">编辑</el-button>
            <el-button v-if="auth.hasPerm('m3:recipe:create')" link type="primary" @click="openVersionCreate(row)">新版本</el-button>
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

    <!-- 新增配方 -->
    <el-dialog v-model="createVisible" title="新增配方（初始草稿版本）" width="860px" destroy-on-close>
      <el-form ref="createFormRef" :model="createForm" :rules="recipeRules" label-width="96px">
        <el-form-item v-if="isAdmin" label="所属站点" prop="siteId">
          <el-select v-model="createForm.siteId" placeholder="默认首个站点" clearable style="width: 260px">
            <el-option v-for="org in siteOptions" :key="org.id" :label="org.name" :value="org.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="配方编码" prop="code"><el-input v-model="createForm.code" placeholder="如 MIX-C30-001" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="配方名称" prop="name"><el-input v-model="createForm.name" placeholder="如 C30 泵送混凝土" /></el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="强度等级" prop="strengthGrade"><el-input v-model="createForm.strengthGrade" placeholder="如 C30（文本）" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="坍落度" prop="slump"><el-input v-model="createForm.slump" placeholder="如 180±20mm" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="抗渗等级" prop="impermeabilityGrade"><el-input v-model="createForm.impermeabilityGrade" placeholder="如 P6 / 无" /></el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="使用场景" prop="usageScenario"><el-input v-model="createForm.usageScenario" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态" prop="status">
              <el-radio-group v-model="createForm.status">
                <el-radio value="ENABLED">启用</el-radio>
                <el-radio value="DISABLED">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="版本说明" prop="changeNote"><el-input v-model="createForm.changeNote" placeholder="初始版本" /></el-form-item>
        <el-form-item label="配方明细">
          <div class="items-editor">
            <el-table :data="createForm.items" border size="small">
              <el-table-column label="材料名称" min-width="130">
                <template #default="{ row }"><el-input v-model="row.materialName" placeholder="如 水泥" /></template>
              </el-table-column>
              <el-table-column label="材料类型" width="130">
                <template #default="{ row }">
                  <el-select v-model="row.materialType" style="width: 100%">
                    <el-option v-for="t in materialTypes" :key="t.value" :label="t.label" :value="t.value" />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="材料编码" width="120">
                <template #default="{ row }"><el-input v-model="row.materialCode" placeholder="可选" /></template>
              </el-table-column>
              <el-table-column label="理论用量(kg/m³)" width="150">
                <template #default="{ row }"><el-input-number v-model="row.theoreticalDosage" :min="0.001" :precision="3" :controls="false" style="width: 100%" /></template>
              </el-table-column>
              <el-table-column label="含水率(%)" width="105">
                <template #default="{ row }"><el-input-number v-model="row.moistureContent" :min="0" :max="100" :precision="3" :controls="false" style="width: 100%" /></template>
              </el-table-column>
              <el-table-column label="损耗率(%)" width="105">
                <template #default="{ row }"><el-input-number v-model="row.lossRate" :min="0" :max="100" :precision="3" :controls="false" style="width: 100%" /></template>
              </el-table-column>
              <el-table-column label="操作" width="70">
                <template #default="{ $index }">
                  <el-button link type="danger" :disabled="createForm.items.length <= 1" @click="createForm.items.splice($index, 1)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
            <el-button link type="primary" :icon="Plus" @click="addItemRow(createForm.items)">添加材料</el-button>
          </div>
        </el-form-item>
        <el-form-item label="备注" prop="remark"><el-input v-model="createForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">保存草稿</el-button>
      </template>
    </el-dialog>

    <!-- 编辑配方基础信息 -->
    <el-dialog v-model="editVisible" title="编辑配方基础信息" width="580px" destroy-on-close>
      <el-form ref="editFormRef" :model="editForm" :rules="recipeRules" label-width="96px">
        <el-form-item label="配方名称" prop="name"><el-input v-model="editForm.name" /></el-form-item>
        <el-form-item label="强度等级" prop="strengthGrade"><el-input v-model="editForm.strengthGrade" /></el-form-item>
        <el-form-item label="坍落度" prop="slump"><el-input v-model="editForm.slump" /></el-form-item>
        <el-form-item label="抗渗等级" prop="impermeabilityGrade"><el-input v-model="editForm.impermeabilityGrade" /></el-form-item>
        <el-form-item label="使用场景" prop="usageScenario"><el-input v-model="editForm.usageScenario" /></el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="editForm.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark"><el-input v-model="editForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitEditRecipe">保存</el-button>
      </template>
    </el-dialog>

    <!-- 草稿/新版本编辑 -->
    <el-dialog v-model="versionVisible" :title="versionMode === 'edit' ? '编辑草稿版本' : '新建版本'" width="860px" destroy-on-close>
      <el-form ref="versionFormRef" :model="versionForm" label-width="96px">
        <el-form-item label="版本说明">
          <el-input v-model="versionForm.changeNote" placeholder="变更说明 / 调整依据" />
        </el-form-item>
        <el-form-item label="配方明细">
          <div class="items-editor">
            <el-table :data="versionForm.items" border size="small">
              <el-table-column label="材料名称" min-width="130">
                <template #default="{ row }"><el-input v-model="row.materialName" /></template>
              </el-table-column>
              <el-table-column label="材料类型" width="130">
                <template #default="{ row }">
                  <el-select v-model="row.materialType" style="width: 100%">
                    <el-option v-for="t in materialTypes" :key="t.value" :label="t.label" :value="t.value" />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="材料编码" width="120">
                <template #default="{ row }"><el-input v-model="row.materialCode" /></template>
              </el-table-column>
              <el-table-column label="理论用量(kg/m³)" width="150">
                <template #default="{ row }"><el-input-number v-model="row.theoreticalDosage" :min="0.001" :precision="3" :controls="false" style="width: 100%" /></template>
              </el-table-column>
              <el-table-column label="含水率(%)" width="105">
                <template #default="{ row }"><el-input-number v-model="row.moistureContent" :min="0" :max="100" :precision="3" :controls="false" style="width: 100%" /></template>
              </el-table-column>
              <el-table-column label="损耗率(%)" width="105">
                <template #default="{ row }"><el-input-number v-model="row.lossRate" :min="0" :max="100" :precision="3" :controls="false" style="width: 100%" /></template>
              </el-table-column>
              <el-table-column label="操作" width="70">
                <template #default="{ $index }">
                  <el-button link type="danger" :disabled="versionForm.items.length <= 1" @click="versionForm.items.splice($index, 1)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
            <el-button link type="primary" :icon="Plus" @click="addItemRow(versionForm.items)">添加材料</el-button>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="versionVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitVersion">保存</el-button>
      </template>
    </el-dialog>

    <!-- 审批 -->
    <el-dialog v-model="approveVisible" title="配方版本审批" width="520px">
      <el-alert type="info" :closable="false" class="rule-tip"
        title="Q-10 审批层级尚未确定：当前为权限点 m3:recipe:approve 控制的单级审批，通过后当前版本生效、原生效版本自动失效；审批角色由角色管理配置，不硬编码岗位。" />
      <el-form label-width="80px">
        <el-form-item label="审批意见">
          <el-input v-model="approveComment" type="textarea" :rows="3" placeholder="通过/驳回说明" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="approveVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="doReview(false)">驳回</el-button>
        <el-button type="primary" :loading="submitting" @click="doReview(true)">通过并生效</el-button>
      </template>
    </el-dialog>

    <!-- 详情 -->
    <el-dialog v-model="detailVisible" title="配方详情与版本历史" width="900px">
      <template v-if="detail">
        <el-descriptions :column="3" border>
          <el-descriptions-item label="配方编码">{{ detail.recipe.code }}</el-descriptions-item>
          <el-descriptions-item label="配方名称">{{ detail.recipe.name }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ detail.recipe.status === 'ENABLED' ? '启用' : '停用' }}</el-descriptions-item>
          <el-descriptions-item label="强度等级">{{ detail.recipe.strengthGrade }}</el-descriptions-item>
          <el-descriptions-item label="坍落度">{{ detail.recipe.slump || '-' }}</el-descriptions-item>
          <el-descriptions-item label="抗渗等级">{{ detail.recipe.impermeabilityGrade || '-' }}</el-descriptions-item>
          <el-descriptions-item label="使用场景" :span="3">{{ detail.recipe.usageScenario || '-' }}</el-descriptions-item>
        </el-descriptions>

        <div class="section-title">版本历史（最新在前，版本不可覆盖）</div>
        <div v-for="version in detail.versions" :key="version.id" class="version-card">
          <div class="version-header">
            <div>
              <strong>V{{ version.versionNo }}</strong>
              <el-tag :type="versionTag(version.status)" size="small" class="version-tag">{{ versionLabel(version.status) }}</el-tag>
              <span class="version-note">{{ version.changeNote || '-' }}</span>
            </div>
            <div class="version-actions">
              <el-button v-if="version.status === 'DRAFT' && auth.hasPerm('m3:recipe:update')" link type="primary" @click="openVersionEdit(version)">编辑草稿</el-button>
              <el-button v-if="version.status === 'DRAFT' && auth.hasPerm('m3:recipe:submit')" link type="success" @click="onSubmitVersion(version)">提交审核</el-button>
              <el-button v-if="version.status === 'PENDING_REVIEW' && auth.hasPerm('m3:recipe:approve')" link type="warning" @click="openApprove(version)">审批</el-button>
              <el-button v-if="version.status === 'EFFECTIVE' && auth.hasPerm('m3:recipe:expire')" link type="danger" @click="onExpire(version)">失效</el-button>
            </div>
          </div>
          <div class="version-meta">
            <span v-if="version.submittedAt">提交：{{ formatTime(version.submittedAt) }}</span>
            <span v-if="version.reviewedAt">审批：{{ formatTime(version.reviewedAt) }}</span>
            <span v-if="version.effectiveAt">生效：{{ formatTime(version.effectiveAt) }}</span>
            <span v-if="version.expiredAt">失效：{{ formatTime(version.expiredAt) }}</span>
            <span v-if="version.reviewComment">意见：{{ version.reviewComment }}</span>
          </div>
          <el-table :data="version.items" border size="small">
            <el-table-column prop="materialName" label="材料" min-width="110" />
            <el-table-column label="类型" width="95">
              <template #default="{ row }">{{ materialTypeLabel(row.materialType) }}</template>
            </el-table-column>
            <el-table-column prop="materialCode" label="材料编码" width="100">
              <template #default="{ row }">{{ row.materialCode || '-' }}</template>
            </el-table-column>
            <el-table-column prop="theoreticalDosage" label="理论用量(kg/m³)" width="140" />
            <el-table-column prop="moistureContent" label="含水率(%)" width="95" />
            <el-table-column prop="lossRate" label="损耗率(%)" width="95" />
            <el-table-column prop="remark" label="备注" min-width="100">
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
          </el-table>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  approveRecipeVersion,
  createRecipe,
  createRecipeVersion,
  expireRecipeVersion,
  fetchRecipeDetail,
  fetchRecipes,
  rejectRecipeVersion,
  submitRecipeVersion,
  updateRecipe,
  updateRecipeVersion,
  type RecipeDetail,
  type RecipeItemInfo,
  type RecipeItemPayload,
  type RecipeVersion
} from '@/api/m3'
import { fetchOrgOptions, type OrgOption } from '@/api/system'
import { useAuthStore } from '@/stores/auth'
import { formatTime } from '@/utils/auth'

const auth = useAuthStore()
const isAdmin = computed(() => auth.roles.includes('ADMIN'))
const loading = ref(false)
const rows = ref<RecipeItemInfo[]>([])
const total = ref(0)
const siteOptions = ref<OrgOption[]>([])
const query = reactive({ page: 1, size: 10, keyword: '', strengthGrade: '', slump: '', impermeabilityGrade: '', status: '' })

const materialTypes = [
  { label: '水泥', value: 'CEMENT' },
  { label: '砂', value: 'SAND' },
  { label: '石', value: 'STONE' },
  { label: '水', value: 'WATER' },
  { label: '外加剂', value: 'ADMIXTURE' },
  { label: '矿物掺合料', value: 'MINERAL' },
  { label: '其他', value: 'OTHER' }
]

function materialTypeLabel(type: string): string {
  return materialTypes.find((t) => t.value === type)?.label || type
}

function versionLabel(status?: string): string {
  const map: Record<string, string> = {
    DRAFT: '草稿',
    PENDING_REVIEW: '待审',
    EFFECTIVE: '生效',
    EXPIRED: '失效'
  }
  return map[status || ''] || status || '-'
}

function versionTag(status?: string): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'EFFECTIVE') return 'success'
  if (status === 'PENDING_REVIEW') return 'warning'
  if (status === 'EXPIRED') return 'danger'
  return 'info'
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchRecipes({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      strengthGrade: query.strengthGrade || undefined,
      slump: query.slump || undefined,
      impermeabilityGrade: query.impermeabilityGrade || undefined,
      status: query.status || undefined
    })
    rows.value = result.list
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.strengthGrade = ''
  query.slump = ''
  query.impermeabilityGrade = ''
  query.status = ''
  loadData(1)
}

const submitting = ref(false)
const recipeRules: FormRules = {
  code: [{ required: true, message: '请输入配方编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入配方名称', trigger: 'blur' }],
  strengthGrade: [{ required: true, message: '请输入强度等级', trigger: 'blur' }]
}

function newItemRow(): RecipeItemPayload {
  return { materialName: '', materialType: 'OTHER', materialCode: '', theoreticalDosage: 0, moistureContent: 0, lossRate: 0 }
}

function addItemRow(items: RecipeItemPayload[]) {
  items.push(newItemRow())
}

function validateItemRows(items: RecipeItemPayload[]): RecipeItemPayload[] | null {
  if (!items.length) {
    ElMessage.warning('至少需要一条配方明细')
    return null
  }
  const names = new Set<string>()
  const result: RecipeItemPayload[] = []
  for (const row of items) {
    const name = (row.materialName || '').trim()
    if (!name) {
      ElMessage.warning('材料名称不能为空')
      return null
    }
    if (names.has(name)) {
      ElMessage.warning(`材料名称重复：${name}`)
      return null
    }
    names.add(name)
    if (!row.theoreticalDosage || row.theoreticalDosage <= 0) {
      ElMessage.warning(`材料「${name}」理论用量必须大于 0`)
      return null
    }
    result.push({
      materialName: name,
      materialType: row.materialType || 'OTHER',
      materialCode: row.materialCode || undefined,
      theoreticalDosage: row.theoreticalDosage,
      moistureContent: row.moistureContent ?? 0,
      lossRate: row.lossRate ?? 0
    })
  }
  return result
}

// 新增
const createVisible = ref(false)
const createFormRef = ref<FormInstance>()
const createForm = reactive({
  siteId: undefined as number | undefined,
  code: '',
  name: '',
  strengthGrade: 'C30',
  slump: '180±20mm',
  impermeabilityGrade: '',
  usageScenario: '',
  status: 'ENABLED',
  changeNote: '初始版本',
  remark: '',
  items: [] as RecipeItemPayload[]
})

function openCreate() {
  createForm.siteId = undefined
  createForm.code = ''
  createForm.name = ''
  createForm.strengthGrade = 'C30'
  createForm.slump = '180±20mm'
  createForm.impermeabilityGrade = ''
  createForm.usageScenario = ''
  createForm.status = 'ENABLED'
  createForm.changeNote = '初始版本'
  createForm.remark = ''
  createForm.items = [
    { materialName: '水泥', materialType: 'CEMENT', materialCode: '', theoreticalDosage: 300, moistureContent: 0, lossRate: 1 },
    { materialName: '砂', materialType: 'SAND', materialCode: '', theoreticalDosage: 750, moistureContent: 5, lossRate: 2 },
    { materialName: '石', materialType: 'STONE', materialCode: '', theoreticalDosage: 1050, moistureContent: 1, lossRate: 2 },
    { materialName: '水', materialType: 'WATER', materialCode: '', theoreticalDosage: 160, moistureContent: 0, lossRate: 0 }
  ]
  createVisible.value = true
}

async function submitCreate() {
  if (!createFormRef.value) return
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) return
  const items = validateItemRows(createForm.items)
  if (!items) return
  submitting.value = true
  try {
    await createRecipe({
      siteId: createForm.siteId,
      code: createForm.code.trim(),
      name: createForm.name.trim(),
      strengthGrade: createForm.strengthGrade.trim(),
      slump: createForm.slump || undefined,
      impermeabilityGrade: createForm.impermeabilityGrade || undefined,
      usageScenario: createForm.usageScenario || undefined,
      status: createForm.status,
      changeNote: createForm.changeNote || undefined,
      remark: createForm.remark || undefined,
      items
    })
    ElMessage.success('配方草稿创建成功')
    createVisible.value = false
    await loadData(1)
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// 编辑基础信息
const editVisible = ref(false)
const editingRecipeId = ref<number | null>(null)
const editFormRef = ref<FormInstance>()
const editForm = reactive({
  name: '',
  strengthGrade: '',
  slump: '',
  impermeabilityGrade: '',
  usageScenario: '',
  status: 'ENABLED',
  remark: ''
})

function openEditRecipe(row: RecipeItemInfo) {
  editingRecipeId.value = row.id
  editForm.name = row.name
  editForm.strengthGrade = row.strengthGrade
  editForm.slump = row.slump || ''
  editForm.impermeabilityGrade = row.impermeabilityGrade || ''
  editForm.usageScenario = row.usageScenario || ''
  editForm.status = row.status
  editForm.remark = row.remark || ''
  editVisible.value = true
}

async function submitEditRecipe() {
  if (!editFormRef.value || !editingRecipeId.value) return
  const valid = await editFormRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const result = await updateRecipe(editingRecipeId.value, {
      name: editForm.name.trim(),
      strengthGrade: editForm.strengthGrade.trim(),
      slump: editForm.slump || undefined,
      impermeabilityGrade: editForm.impermeabilityGrade || undefined,
      usageScenario: editForm.usageScenario || undefined,
      status: editForm.status,
      remark: editForm.remark || undefined
    })
    editVisible.value = false
    if (detailVisible.value) detail.value = result
    ElMessage.success('保存成功')
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

// 详情
const detailVisible = ref(false)
const detail = ref<RecipeDetail | null>(null)

async function openDetail(id: number) {
  detail.value = await fetchRecipeDetail(id)
  detailVisible.value = true
}

async function refreshAfterAction(result: RecipeDetail) {
  detail.value = result
  await loadData()
}

// 版本编辑/新建
const versionVisible = ref(false)
const versionMode = ref<'edit' | 'create'>('edit')
const versionRecipeId = ref<number | null>(null)
const versionEditingId = ref<number | null>(null)
const versionFormRef = ref<FormInstance>()
const versionForm = reactive({
  changeNote: '',
  remark: '',
  items: [] as RecipeItemPayload[]
})

function openVersionEdit(version: RecipeVersion) {
  versionMode.value = 'edit'
  versionRecipeId.value = version.recipeId
  versionEditingId.value = version.id
  versionForm.changeNote = version.changeNote || ''
  versionForm.remark = version.remark || ''
  versionForm.items = version.items.map((i) => ({
    materialName: i.materialName,
    materialCode: i.materialCode || '',
    materialType: i.materialType,
    theoreticalDosage: i.theoreticalDosage,
    moistureContent: i.moistureContent,
    lossRate: i.lossRate,
    remark: i.remark || ''
  }))
  versionVisible.value = true
}

async function openVersionCreate(row: RecipeItemInfo) {
  versionMode.value = 'create'
  versionRecipeId.value = row.id
  versionEditingId.value = null
  versionForm.changeNote = ''
  versionForm.remark = ''
  try {
    const data = detail.value && detail.value.recipe.id === row.id ? detail.value : await fetchRecipeDetail(row.id)
    const base = data.versions[0] || null
    if (base) {
      versionForm.items = base.items.map((i) => ({
        materialName: i.materialName,
        materialCode: i.materialCode || '',
        materialType: i.materialType,
        theoreticalDosage: i.theoreticalDosage,
        moistureContent: i.moistureContent,
        lossRate: i.lossRate,
        remark: i.remark || ''
      }))
    } else {
      versionForm.items = [newItemRow()]
    }
  } catch {
    versionForm.items = [newItemRow()]
  }
  versionVisible.value = true
}

async function submitVersion() {
  const items = validateItemRows(versionForm.items)
  if (!items) return
  submitting.value = true
  try {
    let result: RecipeDetail
    if (versionMode.value === 'edit' && versionEditingId.value) {
      result = await updateRecipeVersion(versionEditingId.value, {
        changeNote: versionForm.changeNote || undefined,
        remark: versionForm.remark || undefined,
        items
      })
      ElMessage.success('草稿版本已保存')
    } else if (versionRecipeId.value) {
      result = await createRecipeVersion(versionRecipeId.value, {
        changeNote: versionForm.changeNote || undefined,
        remark: versionForm.remark || undefined,
        items
      })
      ElMessage.success('新版本草稿已创建')
    } else {
      return
    }
    versionVisible.value = false
    if (detailVisible.value) detail.value = result
    await loadData()
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onSubmitVersion(version: RecipeVersion) {
  if (!detail.value) return
  try {
    await ElMessageBox.confirm(`确认提交配方「${detail.value.recipe.name}」V${version.versionNo} 进入待审吗？`, '提交审核', { type: 'warning' })
    const result = await submitRecipeVersion(version.id)
    ElMessage.success('已提交审核')
    await refreshAfterAction(result)
  } catch {
    // 取消或失败
  }
}

const approveVisible = ref(false)
const approvingVersionId = ref<number | null>(null)
const approveComment = ref('')

function openApprove(version: RecipeVersion) {
  approvingVersionId.value = version.id
  approveComment.value = ''
  approveVisible.value = true
}

async function doReview(approved: boolean) {
  if (!approvingVersionId.value) return
  submitting.value = true
  try {
    const result = approved
      ? await approveRecipeVersion(approvingVersionId.value, approveComment.value || undefined)
      : await rejectRecipeVersion(approvingVersionId.value, approveComment.value || undefined)
    approveVisible.value = false
    ElMessage.success(approved ? '审批通过，版本已生效' : '已驳回至草稿')
    await refreshAfterAction(result)
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onExpire(version: RecipeVersion) {
  if (!detail.value) return
  try {
    await ElMessageBox.confirm(`确认使配方「${detail.value.recipe.name}」V${version.versionNo} 失效吗？`, '版本失效', { type: 'warning' })
    const result = await expireRecipeVersion(version.id)
    ElMessage.success('版本已失效')
    await refreshAfterAction(result)
  } catch {
    // 取消或失败
  }
}

onMounted(async () => {
  await loadData()
  if (isAdmin.value) {
    fetchOrgOptions('SITE').then((data) => (siteOptions.value = data)).catch(() => undefined)
  }
})
</script>

<style scoped>
.section-title {
  margin: 16px 0 10px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}

.version-card {
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  padding: 12px;
  margin-bottom: 12px;
}

.version-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.version-tag {
  margin-left: 8px;
  margin-right: 8px;
}

.version-note {
  color: #4b5563;
  font-size: 13px;
}

.version-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  color: #6b7280;
  font-size: 12px;
  margin-bottom: 8px;
}

.items-editor {
  width: 100%;
}

.rule-tip {
  margin-bottom: 12px;
}
</style>
