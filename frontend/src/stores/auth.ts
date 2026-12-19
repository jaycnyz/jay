import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { changePasswordApi, loginApi, logoutApi, meApi, type MeResponse } from '@/api/auth'

export const useAuthStore = defineStore('auth', () => {
  const me = ref<MeResponse | null>(null)
  const loaded = ref(false)

  const roles = computed(() => me.value?.roles || [])
  const permissions = computed(() => me.value?.permissions || [])
  const menus = computed(() => me.value?.menus || [])
  const mustChangePassword = computed(() => me.value?.mustChangePassword === true)

  function hasPerm(code?: string): boolean {
    if (!code) {
      return true
    }
    if (roles.value.includes('ADMIN')) {
      return true
    }
    return permissions.value.includes(code)
  }

  async function login(username: string, password: string): Promise<void> {
    await loginApi({ username, password })
    await fetchMe()
  }

  async function fetchMe(): Promise<void> {
    me.value = await meApi()
    loaded.value = true
  }

  async function changePassword(oldPassword: string, newPassword: string): Promise<void> {
    await changePasswordApi({ oldPassword, newPassword })
    await fetchMe()
  }

  async function logout(): Promise<void> {
    try {
      await logoutApi()
    } catch {
      // 登出接口异常时仍清理本地登录态
    }
    clearLocal()
  }

  function clearLocal(): void {
    me.value = null
    loaded.value = false
  }

  return {
    me,
    loaded,
    roles,
    permissions,
    menus,
    mustChangePassword,
    hasPerm,
    login,
    fetchMe,
    changePassword,
    logout,
    clearLocal
  }
})
