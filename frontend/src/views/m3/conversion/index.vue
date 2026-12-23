<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-select v-model="recipeId" placeholder="选择配方" filterable style="width: 240px" @change="onRecipeChange">
          <el-option v-for="r in recipeOptions" :key="r.id" :label="`${r.name}（${r.code}）· ${r.strengthGrade}`" :value="r.id" />
        </el-select>
        <el-select v-model="versionId" placeholder="选择版本" style="width: 200px" @change="onVersionChange">
          <el-option v-for="v in versions" :key="v.id" :label="`V${v.versionNo} · ${versionLabel(v.status)}`" :value="v.id" />
        </el-select>
        <el-input-number v-model="volume" :min="0.01" :precision="2" style="width: 150px" />
        <span class="form-tip">方量 m³</span>
        <el-button type="primary" :loading="converting" @click="doConvert">换算并算料</el-button>
        <el-button :loading="costLoading" @click="doCost">单方成本测算</el-button>
      </div>

      <el-alert type="info" :closable="false" class="rule-tip"
        title="换算假设：非水材料施工用量 = 理论用量 × (1 + 含水率%)；施工用水 = 理论用水 - Σ(非水材料理论用量 × 含水率%)；含损耗用量 = 施工用量 × (1 + 损耗率%)。成本假设（Q-09 未定）：仅材料成本 = Σ 理论用量 × (1 + 损耗率) ÷ 1000 × 参考单价(元/吨)，不含人工/能耗/折旧。含水率可在下表临时覆盖用于测算。" />

      <template v-if="overrideRows.length > 0">
        <div class="section-title">{{ selectedVersionLabel }} 理论配合比与含水率参数</div>
        <el-table :data="overrideRows" border size="small" class="section-table">
          <el-table-column prop="materialName" label="材料" min-width="140" />
          <el-table-column label="类型" width="100">
            <template #default="{ row }">{{ materialTypeLabel(row.materialType) }}</template>
          </el-table-column>
          <el-table-column prop="theoreticalDosage" label="理论用量(kg/m³)" width="145" />
          <el-table-column label="含水率(%)（可临时覆盖）" width="200">
            <template #default="{ row }">
              <el-input-number v-if="row.materialType !== 'WATER'" v-model="row.moistureContent" :min="0" :max="100" :precision="3" :controls="false" style="width: 100%" />
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column prop="lossRate" label="损耗率(%)" width="105" />
        </el-table>
      </template>

      <template v-if="conversion">
        <div class="section-title">换算与算料结果（方量 {{ conversion.volume }} m³）</div>
        <el-alert v-if="conversion.missingPriceMaterials.length > 0" type="warning" :closable="false" class="rule-tip"
          :title="`以下材料未维护参考单价，成本未计入：${conversion.missingPriceMaterials.join('、')}`" />
        <el-table :data="conversion.items" border size="small" class="section-table">
          <el-table-column prop="materialName" label="材料" min-width="140" />
          <el-table-column label="类型" width="95">
            <template #default="{ row }">{{ materialTypeLabel(row.materialType) }}</template>
          </el-table-column>
          <el-table-column prop="theoreticalDosage" label="理论用量(kg/m³)" width="140" />
          <el-table-column prop="moistureContent" label="含水率(%)" width="95" />
          <el-table-column prop="lossRate" label="损耗率(%)" width="95" />
          <el-table-column prop="constructionDosage" label="施工配合比(kg/m³)" width="150" />
          <el-table-column prop="dosageWithLoss" label="含损耗(kg/m³)" width="130" />
          <el-table-column prop="totalDosage" label="总用量(kg)" width="120" />
          <el-table-column label="参考单价(元/吨)" width="125">
            <template #default="{ row }">{{ row.unitPrice ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="成本(元/m³)" width="115">
            <template #default="{ row }">{{ row.costPerM3 ?? '-' }}</template>
          </el-table-column>
        </el-table>
        <el-row :gutter="16" class="summary-row">
          <el-col :xs="24" :sm="12">
            <el-card shadow="never" class="metric-card">
              <div class="metric-label">单方材料成本（元/m³）</div>
              <div class="metric-value">{{ conversion.totalCostPerM3 }}</div>
            </el-card>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-card shadow="never" class="metric-card">
              <div class="metric-label">本单方量材料成本合计（元）</div>
              <div class="metric-value">{{ conversion.totalCost }}</div>
            </el-card>
          </el-col>
        </el-row>
      </template>

      <template v-if="costResult">
        <div class="section-title">单方材料成本测算（{{ costResult.recipeName }} V{{ costResult.versionNo }}）</div>
        <el-alert v-if="costResult.missingPriceMaterials.length > 0" type="warning" :closable="false" class="rule-tip"
          :title="`以下材料未维护参考单价，成本未计入：${costResult.missingPriceMaterials.join('、')}`" />
        <el-table :data="costResult.items" border size="small" class="section-table">
          <el-table-column prop="materialName" label="材料" min-width="150" />
          <el-table-column label="类型" width="100">
            <template #default="{ row }">{{ materialTypeLabel(row.materialType) }}</template>
          </el-table-column>
          <el-table-column prop="dosageWithLossPerM3" label="理论用量×损耗(kg/m³)" width="180" />
          <el-table-column label="参考单价(元/吨)" width="130">
            <template #default="{ row }">{{ row.unitPrice ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="成本(元/m³)" width="120">
            <template #default="{ row }">{{ row.costPerM3 ?? '-' }}</template>
          </el-table-column>
        </el-table>
        <el-card shadow="never" class="metric-card">
          <div class="metric-label">单方材料成本合计（元/m³）</div>
          <div class="metric-value">{{ costResult.totalCostPerM3 }}</div>
        </el-card>
      </template>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  convertRecipe,
  fetchRecipeCost,
  fetchRecipeDetail,
  fetchRecipeOptions,
  type ConversionResult,
  type CostResult,
  type RecipeOption,
  type RecipeVersion
} from '@/api/m3'

const recipeOptions = ref<RecipeOption[]>([])
const recipeId = ref<number | undefined>(undefined)
const versionId = ref<number | undefined>(undefined)
const versions = ref<RecipeVersion[]>([])
const volume = ref(10)
const converting = ref(false)
const costLoading = ref(false)
const conversion = ref<ConversionResult | null>(null)
const costResult = ref<CostResult | null>(null)
const overrideRows = ref<Array<{
  materialName: string
  materialType: string
  theoreticalDosage: number
  moistureContent: number
  lossRate: number
}>>([])

const selectedVersionLabel = computed(() => {
  const v = versions.value.find((item) => item.id === versionId.value)
  return v ? `V${v.versionNo}` : ''
})

function versionLabel(status: string): string {
  const map: Record<string, string> = { DRAFT: '草稿', PENDING_REVIEW: '待审', EFFECTIVE: '生效', EXPIRED: '失效' }
  return map[status] || status
}

function materialTypeLabel(type: string): string {
  const map: Record<string, string> = {
    CEMENT: '水泥',
    SAND: '砂',
    STONE: '石',
    WATER: '水',
    ADMIXTURE: '外加剂',
    MINERAL: '矿物掺合料',
    OTHER: '其他'
  }
  return map[type] || type
}

async function onRecipeChange(id?: number) {
  versionId.value = undefined
  versions.value = []
  overrideRows.value = []
  conversion.value = null
  costResult.value = null
  if (!id) return
  const detail = await fetchRecipeDetail(id)
  versions.value = detail.versions
  const effective = detail.versions.find((v) => v.status === 'EFFECTIVE')
  const target = effective || detail.versions[0]
  if (target) {
    versionId.value = target.id
    onVersionChange()
  }
}

function onVersionChange() {
  const version = versions.value.find((v) => v.id === versionId.value)
  conversion.value = null
  costResult.value = null
  overrideRows.value = version
    ? version.items.map((item) => ({
        materialName: item.materialName,
        materialType: item.materialType,
        theoreticalDosage: item.theoreticalDosage,
        moistureContent: item.moistureContent,
        lossRate: item.lossRate
      }))
    : []
}

async function doConvert() {
  if (!versionId.value) {
    ElMessage.warning('请先选择配方版本')
    return
  }
  if (!volume.value || volume.value <= 0) {
    ElMessage.warning('请输入大于 0 的方量')
    return
  }
  converting.value = true
  try {
    const moistureOverrides = overrideRows.value
      .filter((row) => row.materialType !== 'WATER')
      .map((row) => ({ materialName: row.materialName, moistureContent: row.moistureContent }))
    conversion.value = await convertRecipe(versionId.value, {
      volume: volume.value,
      moistureOverrides
    })
  } catch {
    // 请求拦截器已提示
  } finally {
    converting.value = false
  }
}

async function doCost() {
  if (!versionId.value) {
    ElMessage.warning('请先选择配方版本')
    return
  }
  costLoading.value = true
  try {
    costResult.value = await fetchRecipeCost(versionId.value)
  } catch {
    // 请求拦截器已提示
  } finally {
    costLoading.value = false
  }
}

onMounted(async () => {
  recipeOptions.value = await fetchRecipeOptions().catch(() => [])
})
</script>

<style scoped>
.rule-tip {
  margin-bottom: 12px;
}

.section-title {
  margin: 16px 0 10px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}

.section-table {
  margin-bottom: 8px;
}

.summary-row {
  margin-top: 8px;
}

.metric-card {
  margin-bottom: 12px;
}

.metric-label {
  color: #6b7280;
  font-size: 13px;
}

.metric-value {
  margin-top: 8px;
  font-size: 26px;
  font-weight: 600;
  color: #0f2740;
}
</style>
