<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="产线编码 / 名称" clearable style="width: 220px" @keyup.enter="loadData(1)" />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
          <el-option label="启用" value="ENABLED" />
          <el-option label="停用" value="DISABLED" />
        </el-select>
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="spacer" />
        <el-button v-if="auth.hasPerm('m2:line:create')" type="primary" :icon="Plus" @click="openCreate">新增产线</el-button>
      </div>

      <el-alert type="info" :closable="false" class="rule-tip" title="产能口径（默认假设，可配置）：单位可选方量(m³)或车次；日产能为同一产线同一排产日所有未取消任务的合计上限；时段产能为计划时段重叠时段的合计上限；超产能策略 BLOCK 阻止保存，WARN 允许保存并提示。" />

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="code" label="产线编码" min-width="120" />
        <el-table-column prop="name" label="产线名称" min-width="140" />
        <el-table-column label="产能单位" width="90">
          <template #default="{ row }">{{ unitLabel(row.capacityUnit) }}</template>
        </el-table-column>
        <el-table-column label="每日产能" width="110">
          <template #default="{ row }">{{ row.dailyCapacity }} {{ unitLabel(row.capacityUnit) }}</template>
        </el-table-column>
        <el-table-column label="单车方量(m³)" width="110">
          <template #default="{ row }">{{ row.truckVolume }}</template>
        </el-table-column>
        <el-table-column label="超产能策略" width="110">
          <template #default="{ row }">
            <el-tag :type="row.overCapacityPolicy === 'BLOCK' ? 'danger' : 'warning'" size="small">
              {{ row.overCapacityPolicy === 'BLOCK' ? '阻止' : '提示' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时段产能" min-width="200">
          <template #default="{ row }">
            <span v-if="!row.slots || row.slots.length === 0">按日产能</span>
            <el-tag v-for="s in row.slots" :key="s.id" size="small" class="slot-tag">
              {{ s.startTime }}-{{ s.endTime }}：{{ s.capacity }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="85">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="120">
          <template #default="{ row }">{{ row.remark || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button v-if="auth.hasPerm('m2:line:update')" link type="primary" @click="openEdit(row)">编辑</el-button>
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

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑产线' : '新增产线'" width="680px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item v-if="isAdmin && !editingId" label="所属站点" prop="siteId">
          <el-select v-model="form.siteId" placeholder="默认首个站点" clearable style="width: 100%">
            <el-option v-for="org in siteOptions" :key="org.id" :label="org.name" :value="org.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="产线编码" prop="code">
              <el-input v-model="form.code" placeholder="如 LINE-001" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="产线名称" prop="name">
              <el-input v-model="form.name" placeholder="如 1 号搅拌机组" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="产线类型" prop="lineType">
              <el-select v-model="form.lineType" style="width: 100%">
                <el-option label="搅拌楼机组" value="STIRRING_LINE" />
                <el-option label="其他产线" value="OTHER" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="产能单位" prop="capacityUnit">
              <el-select v-model="form.capacityUnit" style="width: 100%">
                <el-option label="方量（m³）" value="VOLUME" />
                <el-option label="车次" value="TRUCK" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="每日产能" prop="dailyCapacity">
              <el-input-number v-model="form.dailyCapacity" :min="0.01" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="单车方量" prop="truckVolume">
              <el-input-number v-model="form.truckVolume" :min="0.01" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="超产能策略" prop="overCapacityPolicy">
              <el-select v-model="form.overCapacityPolicy" style="width: 100%">
                <el-option label="阻止（BLOCK）" value="BLOCK" />
                <el-option label="提示（WARN）" value="WARN" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio value="ENABLED">启用</el-radio>
                <el-radio value="DISABLED">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="时段产能">
          <div class="slot-editor">
            <div class="form-tip">可选；单位与产线产能单位一致，时段不可重叠。</div>
            <div v-for="(slot, index) in form.slots" :key="index" class="slot-row">
              <el-time-picker v-model="slot.startTime" format="HH:mm" value-format="HH:mm" placeholder="开始" style="width: 120px" />
              <span>至</span>
              <el-time-picker v-model="slot.endTime" format="HH:mm" value-format="HH:mm" placeholder="结束" style="width: 120px" />
              <el-input-number v-model="slot.capacity" :min="0.01" :precision="2" placeholder="产能" style="width: 140px" />
              <el-button link type="danger" @click="form.slots.splice(index, 1)">删除</el-button>
            </div>
            <el-button link type="primary" :icon="Plus" @click="form.slots.push({ startTime: '', endTime: '', capacity: 0 })">添加时段</el-button>
          </div>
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
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { createLine, fetchLines, updateLine, type LineItem, type LineSlotPayload } from '@/api/m2'
import { fetchOrgOptions, type OrgOption } from '@/api/system'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const isAdmin = computed(() => auth.roles.includes('ADMIN'))
const loading = ref(false)
const rows = ref<LineItem[]>([])
const total = ref(0)
const siteOptions = ref<OrgOption[]>([])
const query = reactive({ page: 1, size: 10, keyword: '', status: '' })

function unitLabel(unit: string): string {
  return unit === 'TRUCK' ? '车次' : 'm³'
}

async function loadData(page?: number) {
  if (page) query.page = page
  loading.value = true
  try {
    const result = await fetchLines({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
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
  query.status = ''
  loadData(1)
}

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  siteId: undefined as number | undefined,
  code: '',
  name: '',
  lineType: 'STIRRING_LINE',
  capacityUnit: 'VOLUME',
  dailyCapacity: 500,
  truckVolume: 8,
  overCapacityPolicy: 'BLOCK',
  status: 'ENABLED',
  remark: '',
  slots: [] as LineSlotPayload[]
})
const rules: FormRules = {
  code: [{ required: true, message: '请输入产线编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入产线名称', trigger: 'blur' }],
  capacityUnit: [{ required: true, message: '请选择产能单位', trigger: 'change' }],
  dailyCapacity: [{ required: true, message: '请输入每日产能', trigger: 'blur' }],
  truckVolume: [{ required: true, message: '请输入单车方量', trigger: 'blur' }],
  overCapacityPolicy: [{ required: true, message: '请选择超产能策略', trigger: 'change' }]
}

function openCreate() {
  editingId.value = null
  form.siteId = undefined
  form.code = ''
  form.name = ''
  form.lineType = 'STIRRING_LINE'
  form.capacityUnit = 'VOLUME'
  form.dailyCapacity = 500
  form.truckVolume = 8
  form.overCapacityPolicy = 'BLOCK'
  form.status = 'ENABLED'
  form.remark = ''
  form.slots = []
  dialogVisible.value = true
}

function openEdit(row: LineItem) {
  editingId.value = row.id
  form.siteId = row.siteId
  form.code = row.code
  form.name = row.name
  form.lineType = row.lineType
  form.capacityUnit = row.capacityUnit
  form.dailyCapacity = row.dailyCapacity
  form.truckVolume = row.truckVolume
  form.overCapacityPolicy = row.overCapacityPolicy
  form.status = row.status
  form.remark = row.remark || ''
  form.slots = (row.slots || []).map((s) => ({
    startTime: s.startTime,
    endTime: s.endTime,
    capacity: s.capacity,
    remark: s.remark
  }))
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  for (const slot of form.slots) {
    if (!slot.startTime || !slot.endTime) {
      ElMessage.warning('请完整填写时段开始与结束时间')
      return
    }
  }
  submitting.value = true
  try {
    const payload = {
      siteId: editingId.value ? undefined : form.siteId,
      code: form.code.trim(),
      name: form.name.trim(),
      lineType: form.lineType,
      capacityUnit: form.capacityUnit,
      dailyCapacity: form.dailyCapacity,
      truckVolume: form.truckVolume,
      overCapacityPolicy: form.overCapacityPolicy,
      status: form.status,
      remark: form.remark || undefined,
      slots: form.slots
    }
    if (editingId.value) {
      await updateLine(editingId.value, payload)
      ElMessage.success('保存成功')
    } else {
      await createLine(payload)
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

onMounted(async () => {
  await loadData()
  if (isAdmin.value) {
    fetchOrgOptions('SITE').then((data) => (siteOptions.value = data)).catch(() => undefined)
  }
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 14px;
}

.slot-tag {
  margin-right: 6px;
  margin-bottom: 2px;
}

.slot-editor {
  width: 100%;
}

.slot-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
</style>
