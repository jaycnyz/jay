<template>
  <div class="page-container">
    <el-card class="page-card welcome-card" shadow="never">
      <div class="welcome-title">欢迎使用混凝土智力工厂平台</div>
      <div class="welcome-desc">
        当前处于 M0 基础平台阶段，已具备登录认证、用户管理、角色与权限、组织与站点、数据字典与操作审计能力。
        多站与多租户已在数据模型中预留，业务模块（M1-M11）将在后续迭代按 MVP 范围逐步交付。
      </div>
      <el-descriptions :column="3" border class="welcome-info">
        <el-descriptions-item label="当前用户">{{ auth.me?.realName }}（{{ auth.me?.username }}）</el-descriptions-item>
        <el-descriptions-item label="所属组织">{{ auth.me?.orgName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="所属站点">{{ auth.me?.siteName || '集团级' }}</el-descriptions-item>
        <el-descriptions-item label="角色">
          <el-tag v-for="role in auth.me?.roles || []" :key="role" size="small" class="tag-gap">{{ role }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="权限数量">{{ auth.me?.permissions?.length || 0 }}</el-descriptions-item>
        <el-descriptions-item label="可见菜单数">{{ auth.menus.length }}</el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-row :gutter="16" class="module-row">
      <el-col v-for="item in modules" :key="item.title" :xs="24" :sm="12" :md="8">
        <el-card class="page-card module-card" shadow="hover">
          <div class="module-title">{{ item.title }}</div>
          <div class="module-desc">{{ item.desc }}</div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

const modules = [
  { title: '认证与会话', desc: 'JWT 登录/登出、登录失败与退出留痕，支持后续扩展刷新令牌与单点登录。' },
  { title: '用户与角色', desc: '用户创建、编辑、启停、重置密码与角色分配，角色可配置菜单与按钮权限。' },
  { title: '组织与站点', desc: '集团-站点-部门三级组织树，站点维度为多站、多租户与数据隔离预留。' },
  { title: '数据字典', desc: '字典类型与字典项维护，供后续业务模块下拉选项与状态编码统一引用。' },
  { title: '操作审计', desc: '写操作与认证动作统一留痕，支持按操作人、模块、结果与时间范围检索。' },
  { title: '工程基座', desc: 'Spring Boot 3 + PostgreSQL + Flyway + Vue 3 + Docker Compose 一键部署。' }
]
</script>

<style scoped>
.welcome-card {
  margin-bottom: 16px;
}

.welcome-title {
  font-size: 20px;
  font-weight: 600;
  color: #0f2740;
}

.welcome-desc {
  margin: 10px 0 18px;
  color: #4b5563;
  line-height: 1.8;
  font-size: 14px;
}

.tag-gap {
  margin-right: 6px;
}

.module-row {
  margin-top: 4px;
}

.module-card {
  margin-bottom: 16px;
  min-height: 118px;
}

.module-title {
  font-size: 15px;
  font-weight: 600;
  color: #1f2937;
}

.module-desc {
  margin-top: 8px;
  font-size: 13px;
  color: #6b7280;
  line-height: 1.7;
}
</style>
