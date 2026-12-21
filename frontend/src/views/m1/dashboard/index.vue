<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-date-picker
          v-model="timeRange"
          type="datetimerange"
          range-separator="至"
          start-placeholder="浇筑开始时间"
          end-placeholder="浇筑结束时间"
          style="width: 360px"
        />
        <el-button type="primary" :loading="loading" @click="loadData">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <span class="form-tip">按浇筑时间统计；数据范围受当前账号站点权限约束。</span>
      </div>

      <el-row :gutter="16" class="summary-row">
        <el-col :xs="24" :sm="12">
          <el-card shadow="never" class="metric-card">
            <div class="metric-label">订单总数</div>
            <div class="metric-value">{{ dashboard.totalCount }}</div>
          </el-card>
        </el-col>
        <el-col :xs="24" :sm="12">
          <el-card shadow="never" class="metric-card">
            <div class="metric-label">方量合计（m³）</div>
            <div class="metric-value">{{ dashboard.totalVolume }}</div>
          </el-card>
        </el-col>
      </el-row>

      <el-row :gutter="16">
        <el-col :xs="24" :lg="8">
          <el-card shadow="never" class="table-card">
            <template #header>按状态汇总</template>
            <el-table :data="dashboard.statusSummary" border size="small">
              <el-table-column label="状态" min-width="90">
                <template #default="{ row }">{{ statusLabel(row.status) }}</template>
              </el-table-column>
              <el-table-column prop="count" label="订单数" width="80" />
              <el-table-column prop="totalVolume" label="方量(m³)" width="100" />
            </el-table>
          </el-card>
        </el-col>
        <el-col :xs="24" :lg="8">
          <el-card shadow="never" class="table-card">
            <template #header>按工地汇总</template>
            <el-table :data="dashboard.siteSummary" border size="small">
              <el-table-column label="工地" min-width="110">
                <template #default="{ row }">{{ row.constructionSiteName || `#${row.constructionSiteId}` }}</template>
              </el-table-column>
              <el-table-column prop="count" label="订单数" width="80" />
              <el-table-column prop="totalVolume" label="方量(m³)" width="100" />
            </el-table>
          </el-card>
        </el-col>
        <el-col :xs="24" :lg="8">
          <el-card shadow="never" class="table-card">
            <template #header>按日期汇总</template>
            <el-table :data="dashboard.dateSummary" border size="small">
              <el-table-column prop="date" label="浇筑日期" min-width="110" />
              <el-table-column prop="count" label="订单数" width="80" />
              <el-table-column prop="totalVolume" label="方量(m³)" width="100" />
            </el-table>
          </el-card>
        </el-col>
      </el-row>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { fetchOrderDashboard, type OrderDashboard } from '@/api/m1'

const loading = ref(false)
const timeRange = ref<[Date, Date] | null>(null)
const dashboard = reactive<OrderDashboard>({
  totalCount: 0,
  totalVolume: 0,
  statusSummary: [],
  siteSummary: [],
  dateSummary: []
})

function statusLabel(status: string): string {
  const map: Record<string, string> = {
    DRAFT: '草稿',
    CONFIRMED: '已确认',
    IN_PROGRESS: '执行中',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
    VOIDED: '已作废'
  }
  return map[status] || status
}

async function loadData() {
  loading.value = true
  try {
    const data = await fetchOrderDashboard({
      startTime: timeRange.value ? timeRange.value[0].toISOString() : undefined,
      endTime: timeRange.value ? timeRange.value[1].toISOString() : undefined
    })
    Object.assign(dashboard, data)
  } finally {
    loading.value = false
  }
}

function reset() {
  timeRange.value = null
  loadData()
}

onMounted(loadData)
</script>

<style scoped>
.summary-row {
  margin-bottom: 16px;
}

.metric-card {
  margin-bottom: 16px;
}

.metric-label {
  color: #6b7280;
  font-size: 13px;
}

.metric-value {
  margin-top: 8px;
  font-size: 28px;
  font-weight: 600;
  color: #0f2740;
}

.table-card {
  margin-bottom: 16px;
}
</style>
