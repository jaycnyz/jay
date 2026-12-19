import { del, get, post, put, type PageResult } from './request'

export interface RoleBrief {
  id: number
  code: string
  name: string
}

export interface UserItem {
  id: number
  username: string
  realName: string
  phone?: string
  email?: string
  status: string
  orgId: number
  orgName?: string
  siteId?: number
  siteName?: string
  roles: RoleBrief[]
  roleIds: number[]
  lastLoginAt?: string
  createdAt?: string
}

export interface UserQuery {
  page: number
  size: number
  keyword?: string
  status?: string
  orgId?: number
  siteId?: number
}

export interface UserCreatePayload {
  username: string
  password: string
  realName: string
  phone?: string
  email?: string
  orgId?: number
  siteId?: number
  roleIds: number[]
}

export interface UserUpdatePayload {
  realName: string
  phone?: string
  email?: string
  orgId?: number
  siteId?: number
  roleIds: number[]
}

export interface RoleItem {
  id: number
  code: string
  name: string
  description?: string
  dataScope: string
  status: string
  builtIn: boolean
  permissionIds: number[]
  createdAt?: string
}

export interface RoleSavePayload {
  code: string
  name: string
  description?: string
  dataScope: string
  status: string
  permissionIds?: number[]
}

export interface PermissionNode {
  id: number
  parentId?: number
  code: string
  name: string
  type: string
  path?: string
  component?: string
  icon?: string
  sortOrder?: number
  status: string
  children: PermissionNode[]
}

export interface OrgNode {
  id: number
  parentId?: number
  code: string
  name: string
  orgType: string
  sortOrder: number
  status: string
  remark?: string
  children: OrgNode[]
}

export interface OrgOption {
  id: number
  parentId?: number
  code: string
  name: string
  orgType: string
}

export interface OrgSavePayload {
  parentId?: number
  code: string
  name: string
  orgType: string
  sortOrder: number
  status: string
  remark?: string
}

export interface DictType {
  id: number
  code: string
  name: string
  status: string
  remark?: string
  createdAt?: string
}

export interface DictItem {
  id: number
  dictTypeId: number
  label: string
  value: string
  sortOrder: number
  status: string
  remark?: string
}

export interface DictTypePayload {
  code: string
  name: string
  status: string
  remark?: string
}

export interface DictItemPayload {
  label: string
  value: string
  sortOrder: number
  status: string
  remark?: string
}

export interface AuditLogItem {
  id: number
  userId?: number
  username?: string
  siteId?: number
  module: string
  action: string
  description?: string
  requestUri?: string
  httpMethod?: string
  requestParams?: string
  result: string
  errorMessage?: string
  ip?: string
  durationMs?: number
  createdAt: string
}

export interface AuditQuery {
  page: number
  size: number
  keyword?: string
  module?: string
  result?: string
  startTime?: string
  endTime?: string
}

// 用户
export function fetchUsers(params: UserQuery): Promise<PageResult<UserItem>> {
  return get<PageResult<UserItem>>('/system/users', params as unknown as Record<string, unknown>)
}
export function createUser(data: UserCreatePayload): Promise<UserItem> {
  return post<UserItem>('/system/users', data)
}
export function updateUser(id: number, data: UserUpdatePayload): Promise<UserItem> {
  return put<UserItem>(`/system/users/${id}`, data)
}
export function updateUserStatus(id: number, status: string): Promise<void> {
  return put<void>(`/system/users/${id}/status`, { status })
}
export function resetUserPassword(id: number, password: string): Promise<void> {
  return put<void>(`/system/users/${id}/password/reset`, { password })
}
export function deleteUser(id: number): Promise<void> {
  return del<void>(`/system/users/${id}`)
}

// 角色与权限
export function fetchRoles(keyword?: string): Promise<RoleItem[]> {
  return get<RoleItem[]>('/system/roles', { keyword })
}
export function fetchRoleOptions(): Promise<RoleBrief[]> {
  return get<RoleBrief[]>('/system/roles/options')
}
export function createRole(data: RoleSavePayload): Promise<RoleItem> {
  return post<RoleItem>('/system/roles', data)
}
export function updateRole(id: number, data: RoleSavePayload): Promise<RoleItem> {
  return put<RoleItem>(`/system/roles/${id}`, data)
}
export function deleteRole(id: number): Promise<void> {
  return del<void>(`/system/roles/${id}`)
}
export function fetchPermissionTree(): Promise<PermissionNode[]> {
  return get<PermissionNode[]>('/system/permissions/tree')
}

// 组织与站点
export function fetchOrgTree(): Promise<OrgNode[]> {
  return get<OrgNode[]>('/system/orgs/tree')
}
export function fetchOrgOptions(orgType?: string): Promise<OrgOption[]> {
  return get<OrgOption[]>('/system/orgs/options', { orgType })
}
export function createOrg(data: OrgSavePayload): Promise<OrgNode> {
  return post<OrgNode>('/system/orgs', data)
}
export function updateOrg(id: number, data: OrgSavePayload): Promise<OrgNode> {
  return put<OrgNode>(`/system/orgs/${id}`, data)
}
export function deleteOrg(id: number): Promise<void> {
  return del<void>(`/system/orgs/${id}`)
}

// 数据字典
export function fetchDictTypes(keyword?: string): Promise<DictType[]> {
  return get<DictType[]>('/system/dict-types', { keyword })
}
export function createDictType(data: DictTypePayload): Promise<DictType> {
  return post<DictType>('/system/dict-types', data)
}
export function updateDictType(id: number, data: DictTypePayload): Promise<DictType> {
  return put<DictType>(`/system/dict-types/${id}`, data)
}
export function deleteDictType(id: number): Promise<void> {
  return del<void>(`/system/dict-types/${id}`)
}
export function fetchDictItems(typeId: number): Promise<DictItem[]> {
  return get<DictItem[]>(`/system/dict-types/${typeId}/items`)
}
export function createDictItem(typeId: number, data: DictItemPayload): Promise<DictItem> {
  return post<DictItem>(`/system/dict-types/${typeId}/items`, data)
}
export function updateDictItem(itemId: number, data: DictItemPayload): Promise<DictItem> {
  return put<DictItem>(`/system/dict-items/${itemId}`, data)
}
export function deleteDictItem(itemId: number): Promise<void> {
  return del<void>(`/system/dict-items/${itemId}`)
}

// 审计日志
export function fetchAuditLogs(params: AuditQuery): Promise<PageResult<AuditLogItem>> {
  return get<PageResult<AuditLogItem>>('/system/audit-logs', params as unknown as Record<string, unknown>)
}
