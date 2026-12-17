import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { loginApi, logoutApi, meApi, type MeResponse } from '@/api/auth'
import { clearToken, getToken, setToken } from '@/utils/auth'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(getToken())
  const me = ref<MeResponse | null>(null)
  const loaded = ref(false)

  const roles = computed(() => me.value?.roles || [])
  const permissions = computed(() => me.value?.permissions || [])
  const menus = computed(() => me.value?.menus || [])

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
    const result = await loginApi({ username, password })
    token.value = result.token
    setToken(result.token)
    await fetchMe()
  }

  async function fetchMe(): Promise<void> {
    me.value = await meApi()
    loaded.value = true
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
    token.value = ''
    me.value = null
    loaded.value = false
    clearToken()
  }

  return {
    token,
    me,
    loaded,
    roles,
    permissions,
    menus,
    hasPerm,
    login,
    fetchMe,
    logout,
    clearLocal
  }
})
