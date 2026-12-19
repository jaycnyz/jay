import { get, post, put } from './request'

export interface LoginRequest {
  username: string
  password: string
}

export interface LoginResponse {
  token: string
  tokenType: string
  expiresIn: number
  userId: number
  username: string
  realName: string
  mustChangePassword: boolean
}

export interface MenuNode {
  id: number
  parentId?: number
  code: string
  name: string
  type: string
  path?: string
  component?: string
  icon?: string
  sortOrder?: number
  children: MenuNode[]
}

export interface MeResponse {
  id: number
  username: string
  realName: string
  orgId: number
  orgName?: string
  siteId?: number
  siteName?: string
  roles: string[]
  permissions: string[]
  menus: MenuNode[]
  mustChangePassword: boolean
}

export interface ChangePasswordRequest {
  oldPassword: string
  newPassword: string
}

export function loginApi(data: LoginRequest): Promise<LoginResponse> {
  return post<LoginResponse>('/auth/login', data)
}

export function logoutApi(): Promise<void> {
  return post<void>('/auth/logout')
}

export function meApi(): Promise<MeResponse> {
  return get<MeResponse>('/auth/me')
}

export function changePasswordApi(data: ChangePasswordRequest): Promise<LoginResponse> {
  return put<LoginResponse>('/auth/password', data)
}
