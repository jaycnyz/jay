import { get, post, put, type PageResult } from './request'

export interface LineSlotPayload {
  startTime: string
  endTime: string
  capacity: number
  remark?: string
}

export interface LineSlot {
  id: number
  startTime: string
  endTime: string
  capacity: number
  remark?: string
}

export interface LineItem {
  id: number
  siteId: number
  code: string
  name: string
  lineType: string
  capacityUnit: string
  dailyCapacity: number
  truckVolume: number
  overCapacityPolicy: string
  status: string
  remark?: string
  slots: LineSlot[]
  createdAt?: string
}

export interface LinePayload {
  siteId?: number
  code: string
  name: string
  lineType?: string
  capacityUnit: string
  dailyCapacity: number
  truckVolume: number
  overCapacityPolicy: string
  status: string
  remark?: string
  slots: LineSlotPayload[]
}

export interface LineOption {
  id: number
  siteId: number
  code: string
  name: string
  capacityUnit: string
  dailyCapacity: number
  truckVolume: number
  overCapacityPolicy: string
}

export interface TaskItem {
  id: number
  siteId: number
  taskNo: string
  orderId: number
  orderNo?: string
  customerName?: string
  constructionSiteId: number
  constructionSiteName?: string
  pouringTime?: string
  lineId: number
  lineName?: string
  planDate: string
  plannedStart: string
  plannedEnd: string
  priority: number
  isInserted: boolean
  strengthGrade: string
  volume: number
  truckVolume: number
  truckCount: number
  recipeVersionPlaceholder?: string
  recipeVersionId?: number
  status: string
  remark?: string
  createdAt?: string
  capacityWarnings?: string[]
}

export interface TaskCreatePayload {
  orderId?: number
  lineId?: number
  planDate: string
  startTime: string
  endTime: string
  volume?: number
  priority?: number
  isInserted?: boolean
  truckVolume?: number
  recipeVersionPlaceholder?: string
  recipeVersionId?: number
  remark?: string
}

export interface TaskUpdatePayload {
  lineId?: number
  planDate: string
  startTime: string
  endTime: string
  volume: number
  priority?: number
  isInserted?: boolean
  truckVolume?: number
  recipeVersionPlaceholder?: string
  recipeVersionId?: number
  remark?: string
}

export interface ScheduleDraftPayload {
  orderIds: number[]
  lineId?: number
  planDate: string
  startTime: string
  durationMinutes?: number
  priority?: number
}

export interface ScheduleDraftResult {
  tasks: TaskItem[]
  warnings: string[]
}

export interface CapacitySlot {
  startTime: string
  endTime: string
  capacity: number
  usedCapacity: number
  over: boolean
}

export interface CapacityRow {
  planDate: string
  lineId: number
  lineName: string
  capacityUnit: string
  dailyCapacity: number
  usedCapacity: number
  over: boolean
  slots: CapacitySlot[]
}

export interface ConflictItem {
  type: string
  taskId: number
  taskNo: string
  relatedTaskId?: number
  relatedTaskNo?: string
  orderId?: number
  orderNo?: string
  constructionSiteId?: number
  constructionSiteName?: string
  plannedStart?: string
  plannedEnd?: string
  requiredPouringTime?: string
  message: string
}

export interface HandoverItem {
  id: number
  siteId: number
  lineId: number
  lineName?: string
  shiftDate: string
  shiftName: string
  handoverUserId?: number
  handoverUserName?: string
  outputVolume: number
  outputTrucks: number
  unfinishedSummary?: string
  remark?: string
  createdAt?: string
}

export interface HandoverPayload {
  lineId?: number
  shiftDate: string
  shiftName: string
  outputVolume?: number
  outputTrucks?: number
  unfinishedSummary?: string
  remark?: string
}

export function fetchLines(params: Record<string, unknown>): Promise<PageResult<LineItem>> {
  return get<PageResult<LineItem>>('/m2/lines', params)
}
export function fetchLineOptions(): Promise<LineOption[]> {
  return get<LineOption[]>('/m2/lines/options')
}
export function createLine(data: LinePayload): Promise<LineItem> {
  return post<LineItem>('/m2/lines', data)
}
export function updateLine(id: number, data: LinePayload): Promise<LineItem> {
  return put<LineItem>(`/m2/lines/${id}`, data)
}

export function fetchTasks(params: Record<string, unknown>): Promise<PageResult<TaskItem>> {
  return get<PageResult<TaskItem>>('/m2/tasks', params)
}
export function fetchTask(id: number): Promise<TaskItem> {
  return get<TaskItem>(`/m2/tasks/${id}`)
}
export function createTask(data: TaskCreatePayload): Promise<TaskItem> {
  return post<TaskItem>('/m2/tasks', data)
}
export function updateTask(id: number, data: TaskUpdatePayload): Promise<TaskItem> {
  return put<TaskItem>(`/m2/tasks/${id}`, data)
}
export function dispatchTask(id: number): Promise<TaskItem> {
  return post<TaskItem>(`/m2/tasks/${id}/dispatch`)
}
export function startTask(id: number): Promise<TaskItem> {
  return post<TaskItem>(`/m2/tasks/${id}/start`)
}
export function completeTask(id: number): Promise<TaskItem> {
  return post<TaskItem>(`/m2/tasks/${id}/complete`)
}
export function cancelTask(id: number, reason?: string): Promise<TaskItem> {
  return post<TaskItem>(`/m2/tasks/${id}/cancel`, { reason })
}

export function fetchCapacity(params: Record<string, unknown>): Promise<CapacityRow[]> {
  return get<CapacityRow[]>('/m2/schedule/capacity', params)
}
export function fetchConflicts(params: Record<string, unknown>): Promise<ConflictItem[]> {
  return get<ConflictItem[]>('/m2/schedule/conflicts', params)
}
export function generateDrafts(data: ScheduleDraftPayload): Promise<ScheduleDraftResult> {
  return post<ScheduleDraftResult>('/m2/schedule/drafts', data)
}

export function fetchHandovers(params: Record<string, unknown>): Promise<PageResult<HandoverItem>> {
  return get<PageResult<HandoverItem>>('/m2/shift-handovers', params)
}
export function createHandover(data: HandoverPayload): Promise<HandoverItem> {
  return post<HandoverItem>('/m2/shift-handovers', data)
}
