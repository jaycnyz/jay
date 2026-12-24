import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { public: true, title: '登录' }
  },
  {
    path: '/',
    component: () => import('@/layout/index.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '首页' }
      },
      {
        path: 'change-password',
        name: 'ChangePassword',
        component: () => import('@/views/password/index.vue'),
        meta: { title: '修改密码' }
      },
      {
        path: 'system/users',
        name: 'SystemUsers',
        component: () => import('@/views/system/user/index.vue'),
        meta: { title: '用户管理', permission: 'system:user:list' }
      },
      {
        path: 'system/roles',
        name: 'SystemRoles',
        component: () => import('@/views/system/role/index.vue'),
        meta: { title: '角色管理', permission: 'system:role:list' }
      },
      {
        path: 'system/orgs',
        name: 'SystemOrgs',
        component: () => import('@/views/system/org/index.vue'),
        meta: { title: '组织与站点', permission: 'system:org:list' }
      },
      {
        path: 'system/dicts',
        name: 'SystemDicts',
        component: () => import('@/views/system/dict/index.vue'),
        meta: { title: '数据字典', permission: 'system:dict:list' }
      },
      {
        path: 'system/audit-logs',
        name: 'SystemAuditLogs',
        component: () => import('@/views/system/audit/index.vue'),
        meta: { title: '审计日志', permission: 'system:audit:list' }
      },
      {
        path: 'm1/customers',
        name: 'M1Customers',
        component: () => import('@/views/m1/customer/index.vue'),
        meta: { title: '客户与工地', permission: 'm1:customer:list' }
      },
      {
        path: 'm1/contracts',
        name: 'M1Contracts',
        component: () => import('@/views/m1/contract/index.vue'),
        meta: { title: '合同与价格', permission: 'm1:contract:list' }
      },
      {
        path: 'm1/orders',
        name: 'M1Orders',
        component: () => import('@/views/m1/order/index.vue'),
        meta: { title: '要货订单', permission: 'm1:order:list' }
      },
      {
        path: 'm1/payments',
        name: 'M1Payments',
        component: () => import('@/views/m1/payment/index.vue'),
        meta: { title: '回款登记', permission: 'm1:payment:list' }
      },
      {
        path: 'm1/dashboard',
        name: 'M1Dashboard',
        component: () => import('@/views/m1/dashboard/index.vue'),
        meta: { title: '订单看板', permission: 'm1:dashboard:view' }
      },
      {
        path: 'm2/lines',
        name: 'M2Lines',
        component: () => import('@/views/m2/line/index.vue'),
        meta: { title: '产线产能', permission: 'm2:line:list' }
      },
      {
        path: 'm2/schedule',
        name: 'M2Schedule',
        component: () => import('@/views/m2/schedule/index.vue'),
        meta: { title: '排产看板', permission: 'm2:schedule:list' }
      },
      {
        path: 'm2/tasks',
        name: 'M2Tasks',
        component: () => import('@/views/m2/task/index.vue'),
        meta: { title: '生产任务单', permission: 'm2:task:list' }
      },
      {
        path: 'm2/handovers',
        name: 'M2Handovers',
        component: () => import('@/views/m2/handover/index.vue'),
        meta: { title: '交接班记录', permission: 'm2:handover:list' }
      },
      {
        path: 'm3/recipes',
        name: 'M3Recipes',
        component: () => import('@/views/m3/recipe/index.vue'),
        meta: { title: '配方库', permission: 'm3:recipe:list' }
      },
      {
        path: 'm3/trials',
        name: 'M3Trials',
        component: () => import('@/views/m3/trial/index.vue'),
        meta: { title: '试配记录', permission: 'm3:trial:list' }
      },
      {
        path: 'm3/conversion',
        name: 'M3Conversion',
        component: () => import('@/views/m3/conversion/index.vue'),
        meta: { title: '换算与算料', permission: 'm3:conversion:list' }
      },
      {
        path: 'm3/prices',
        name: 'M3Prices',
        component: () => import('@/views/m3/price/index.vue'),
        meta: { title: '材料单价', permission: 'm3:price:list' }
      },
      {
        path: 'm4/materials',
        name: 'M4Materials',
        component: () => import('@/views/m4/material/index.vue'),
        meta: { title: '供应商与材料', permission: 'm4:material:list' }
      },
      {
        path: 'm4/purchases',
        name: 'M4Purchases',
        component: () => import('@/views/m4/purchase/index.vue'),
        meta: { title: '采购与到货', permission: 'm4:purchase:list' }
      },
      {
        path: 'm4/weigh',
        name: 'M4Weigh',
        component: () => import('@/views/m4/weigh/index.vue'),
        meta: { title: '过磅与入库', permission: 'm4:weigh:list' }
      },
      {
        path: 'm4/inventory',
        name: 'M4Inventory',
        component: () => import('@/views/m4/inventory/index.vue'),
        meta: { title: '库存台账', permission: 'm4:inventory:list' }
      },
      {
        path: 'm4/stocktakes',
        name: 'M4Stocktakes',
        component: () => import('@/views/m4/stocktake/index.vue'),
        meta: { title: '盘点', permission: 'm4:stocktake:list' }
      },
      {
        path: 'm4/returns',
        name: 'M4Returns',
        component: () => import('@/views/m4/return/index.vue'),
        meta: { title: '退货', permission: 'm4:return:list' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/dashboard'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to) => {
  document.title = to.meta.title ? `${to.meta.title} - 混凝土智力工厂平台` : '混凝土智力工厂平台'
  const auth = useAuthStore()
  if (!auth.loaded) {
    try {
      await auth.fetchMe()
    } catch {
      auth.clearLocal()
    }
  }
  if (to.meta.public) {
    if (to.path === '/login' && auth.me) {
      return auth.mustChangePassword ? '/change-password' : '/'
    }
    return true
  }
  if (!auth.me) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (auth.mustChangePassword && to.path !== '/change-password') {
    return '/change-password'
  }
  const permission = to.meta.permission as string | undefined
  if (permission && !auth.hasPerm(permission)) {
    ElMessage.warning('无权限访问该页面')
    return '/dashboard'
  }
  return true
})

export default router
