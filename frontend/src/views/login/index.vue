<template>
  <div class="login-page">
    <div class="login-panel">
      <div class="login-brand">
        <div class="login-title">混凝土智力工厂平台</div>
        <div class="login-desc">预拌混凝土搅拌站生产经营一体化平台</div>
      </div>
      <el-form ref="formRef" :model="form" :rules="rules" size="large" @keyup.enter="onSubmit">
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="请输入用户名" autocomplete="username">
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            show-password
            autocomplete="current-password"
          >
            <template #prefix><el-icon><Lock /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" class="login-btn" :loading="loading" @click="onSubmit">登录</el-button>
        </el-form-item>
      </el-form>
      <div class="login-footer">M0 基础平台 · 单站单租户起步</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { FormInstance, FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({
  username: '',
  password: ''
})
const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function onSubmit() {
  if (!formRef.value) {
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  loading.value = true
  try {
    await auth.login(form.username.trim(), form.password)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.push(redirect)
  } catch {
    // 错误提示由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #0f2740 0%, #1d4e78 55%, #2f7d95 100%);
  padding: 20px;
}

.login-panel {
  width: 400px;
  background: #ffffff;
  border-radius: 12px;
  padding: 36px 36px 26px;
  box-shadow: 0 20px 50px rgba(8, 28, 48, 0.35);
}

.login-brand {
  margin-bottom: 28px;
  text-align: center;
}

.login-title {
  font-size: 22px;
  font-weight: 700;
  color: #0f2740;
}

.login-desc {
  margin-top: 8px;
  font-size: 13px;
  color: #6b7280;
}

.login-btn {
  width: 100%;
}

.login-footer {
  margin-top: 8px;
  text-align: center;
  font-size: 12px;
  color: #9ca3af;
}
</style>
