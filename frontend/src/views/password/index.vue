<template>
  <div class="page-container">
    <el-card class="page-card password-card" shadow="never">
      <template #header>
        <div class="card-title">{{ auth.mustChangePassword ? '首次登录请修改初始密码' : '修改密码' }}</div>
      </template>
      <el-alert
        v-if="auth.mustChangePassword"
        type="warning"
        :closable="false"
        show-icon
        title="当前账号使用初始密码或管理员重置后的临时密码，修改密码后才能使用其他功能。"
        class="password-tip"
      />
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px" class="password-form">
        <el-form-item label="原密码" prop="oldPassword">
          <el-input v-model="form.oldPassword" type="password" show-password placeholder="请输入原密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="form.newPassword" type="password" show-password placeholder="8-64 位新密码" />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="submitting" @click="onSubmit">确认修改</el-button>
          <el-button v-if="!auth.mustChangePassword" @click="router.push('/dashboard')">返回首页</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const formRef = ref<FormInstance>()
const submitting = ref(false)
const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const rules: FormRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 8, max: 64, message: '密码长度需为 8-64 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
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
    await auth.changePassword(form.oldPassword, form.newPassword)
    ElMessage.success('密码修改成功')
    await router.push('/dashboard')
  } catch {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.password-card {
  max-width: 620px;
}

.card-title {
  font-size: 16px;
  font-weight: 600;
}

.password-tip {
  margin-bottom: 18px;
}

.password-form {
  max-width: 460px;
}
</style>
