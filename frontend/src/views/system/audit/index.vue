<template>
  <div class="page-container">
    <el-card class="page-card" shadow="never">
      <div class="toolbar">
        <el-input
          v-model="query.keyword"
          placeholder="操作人 / 模块 / 动作 / 路径"
          clearable
          style="width: 220px"
          @keyup.enter="loadData(1)"
        />
        <el-select v-model="query.module" placeholder="模块" clearable style="width: 150px">
          <el-option v-for="m in modules" :key="m" :label="m" :value="m" />
        </el-select>
        <el-select v-model="query.result" placeholder="结果" clearable style="width: 120px">
          <el-option label="成功" value="SUCCESS" />
          <el-option label="失败" value="FAIL" />
        </el-select>
        <el-date-picker
          v-model="timeRange"
          type="datetimerange"
          range-separator="至"
          start-placeholder="开始时间"
          end-placeholder="结束时间"
          style="width: 340px"
        />
        <el-button type="primary" @click="loadData(1)">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="detail-box">
              <div><strong>请求参数：</strong></div>
              <pre class="detail-pre">{{ row.requestParams || '无' }}</pre>
              <template v-if="row.errorMessage">
                <div><strong>失败原因：</strong>{{ row.errorMessage }}</div>
              </template>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="时间" min-width="165">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="username" label="操作人" min-width="110">
          <template #default="{ row }">{{ row.username || '-' }}</template>
        </el-table-column>
        <el-table-column prop="siteId" label="站点ID" width="90">
          <template #default="{ row }">{{ row.siteId ?? '-' }}</template>
        </el-table-column>
        <el-table-column prop="module" label="模块" min-width="110" />
        <el-table-column prop="action" label="动作" min-width="130" />
        <el-table-column prop="description" label="描述" min-width="150">
          <template #default="{ row }">{{ row.description || '-' }}</template>
        </el-table-column>
        <el-table-column label="请求" min-width="220">
          <template #default="{ row }">
            <span v-if="row.httpMethod">{{ row.httpMethod }} {{ row.requestUri }}</span>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column prop="ip" label="IP" min-width="120">
          <template #default="{ row }">{{ row.ip || '-' }}</template>
        </el-table-column>
        <el-table-column label="耗时" width="90">
          <template #default="{ row }">{{ row.durationMs != null ? `${row.durationMs} ms` : '-' }}</template>
        </el-table-column>
        <el-table-column label="结果" width="90">
          <template #default="{ row }">
            <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'" size="small">
              {{ row.result === 'SUCCESS' ? '成功' : '失败' }}
            </el-tag>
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
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { fetchAuditLogs, type AuditLogItem } from '@/api/system'
import { formatTime } from '@/utils/auth'

const loading = ref(false)
const rows = ref<AuditLogItem[]>([])
const total = ref(0)
const timeRange = ref<[Date, Date] | null>(null)
const modules = ['认证', '用户管理', '角色管理', '组织与站点', '数据字典']

const query = reactive({
  page: 1,
  size: 10,
  keyword: '',
  module: '',
  result: ''
})

async function loadData(page?: number) {
  if (page) {
    query.page = page
  }
  loading.value = true
  try {
    const result = await fetchAuditLogs({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      module: query.module || undefined,
      result: query.result || undefined,
      startTime: timeRange.value ? timeRange.value[0].toISOString() : undefined,
      endTime: timeRange.value ? timeRange.value[1].toISOString() : undefined
    })
    rows.value = result.list
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.module = ''
  query.result = ''
  timeRange.value = null
  loadData(1)
}

onMounted(loadData)
</script>

<style scoped>
.detail-box {
  padding: 8px 24px;
  color: #4b5563;
  font-size: 13px;
  line-height: 1.7;
}

.detail-pre {
  margin: 6px 0 10px;
  padding: 10px;
  background: #f9fafb;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 220px;
  overflow: auto;
}
</style>
