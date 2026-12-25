import { get, post, put, type PageResult } from './request'

// ---------- 供应商与材料档案 ----------

export interface SupplierItem {
  id: number
  siteId: number
  code: string
  name: string
  contactName?: string
  contactPhone?: string
  address?: string
  status: string
  remark?: string
  createdAt?: string
}

export interface SupplierSavePayload {
  siteId?: number
  code: string
  name: string
  contactName?: string
  contactPhone?: string
  address?: string
  status: string
  remark?: string
}

export interface SupplierOption {
  id: number
  code: string
  name: string
}

export interface MaterialItem {
  id: number
  siteId: number
  materialName: string
  materialCode?: string
  unit: string
  materialType: string
  safetyStock: number
  status: string
  remark?: string
  createdAt?: string
}

export interface MaterialSavePayload {
  siteId?: number
  materialName: string
  materialCode?: string
  unit?: string
  materialType: string
  safetyStock?: number
  status: string
  remark?: string
}

export interface MaterialOption {
  id: number
  materialName: string
  materialCode?: string
  unit: string
  materialType: string
  safetyStock: number
}

// ---------- 采购订单与到货预约 ----------

export interface PurchaseItem {
  id: number
  siteId: number
  orderNo: string
  supplierId: number
  supplierName?: string
  materialId: number
  materialName?: string
  materialUnit?: string
  quantity: number
  unitPrice: number
  orderDate: string
  expectedDate?: string
  status: string
  remark?: string
  createdAt?: string
}

export interface PurchaseSavePayload {
  supplierId: number
  materialId: number
  quantity: number
  unitPrice: number
  orderDate: string
  expectedDate?: string
  remark?: string
}

export interface AppointmentItem {
  id: number
  siteId: number
  appointmentNo: string
  purchaseOrderId: number
  orderNo?: string
  supplierId?: number
  supplierName?: string
  materialId?: number
  materialName?: string
  appointmentTime: string
  vehicleNo?: string
  driverName?: string
  driverPhone?: string
  status: string
  remark?: string
  createdAt?: string
}

export interface AppointmentSavePayload {
  purchaseOrderId: number
  appointmentTime: string
  vehicleNo?: string
  driverName?: string
  driverPhone?: string
  remark?: string
}

// ---------- 过磅、检验与批次入库 ----------

export interface WeighAdapter {
  source: string
  supported: boolean
  note: string
}

export interface WeighReading {
  grossWeight?: number
  tareWeight?: number
  netWeight?: number
  vehicleNo?: string
  weighedAt?: string
  rawPayload?: string
}

export interface WeighItem {
  id: number
  siteId: number
  billNo: string
  vehicleNo: string
  materialId: number
  materialName?: string
  materialUnit?: string
  supplierId: number
  supplierName?: string
  purchaseOrderId?: number
  orderNo?: string
  appointmentId?: number
  grossWeight: number
  tareWeight: number
  netWeight: number
  weighedAt: string
  photoUrl?: string
  source: string
  status: string
  remark?: string
  createdAt?: string
}

export interface WeighCreatePayload {
  vehicleNo: string
  materialId: number
  supplierId: number
  purchaseOrderId?: number
  appointmentId?: number
  grossWeight: number
  tareWeight: number
  netWeight: number
  weighedAt: string
  photoUrl?: string
  remark?: string
}

export interface InspectionItemConfig {
  id: number
  siteId: number
  itemName: string
  itemCode?: string
  materialType?: string
  unit?: string
  sortOrder: number
  status: string
  remark?: string
}

export interface InspectionItemSavePayload {
  siteId?: number
  itemName: string
  itemCode?: string
  materialType?: string
  unit?: string
  sortOrder?: number
  status: string
  remark?: string
}

export interface InspectionResultPayload {
  itemId: number
  resultValue: string
  qualified: boolean
}

export interface InspectionCreatePayload {
  weighRecordId: number
  moistureContent?: number
  inspectedAt?: string
  conclusion: string
  remark?: string
  items: InspectionResultPayload[]
}

export interface BatchItem {
  id: number
  siteId: number
  batchNo: string
  materialId: number
  materialName?: string
  materialUnit?: string
  supplierId: number
  supplierName?: string
  weighRecordId: number
  purchaseOrderId?: number
  netWeight: number
  moistureContent: number
  inspectionConclusion: string
  inspectionId?: number
  status: string
  inboundTime?: string
  remark?: string
  createdAt?: string
  stockQuantity?: number
  returnedQuantity?: number
}

// ---------- 库存、领用与倒冲 ----------

export interface StockSummary {
  materialId: number
  materialName: string
  materialCode?: string
  materialType: string
  unit: string
  totalQuantity: number
  safetyStock: number
  belowSafety: boolean
  batchCount: number
}

export interface BatchStockItem {
  batchId: number
  batchNo: string
  materialId: number
  materialName: string
  unit: string
  quantity: number
  inboundTime?: string
}

export interface LedgerItem {
  id: number
  siteId: number
  materialId: number
  materialName?: string
  unit?: string
  batchId?: number
  batchNo?: string
  bizType: string
  direction: string
  quantity: number
  referenceType?: string
  referenceId?: number
  referenceNo?: string
  occurredAt: string
  remark?: string
  createdAt?: string
}

export interface IssueItem {
  id: number
  siteId: number
  issueNo: string
  issueType: string
  taskId?: number
  recipeVersionId?: number
  materialId: number
  materialName?: string
  unit?: string
  batchId?: number
  quantity: number
  theoreticalQuantity?: number
  diffQuantity?: number
  occurredAt: string
  remark?: string
  createdAt?: string
}

export interface IssueCreatePayload {
  materialId: number
  batchId?: number
  quantity: number
  occurredAt?: string
  remark?: string
}

export interface BackflushTaskOption {
  id: number
  taskNo: string
  orderNo?: string
  strengthGrade: string
  volume: number
  status: string
  recipeVersionId?: number
  recipeVersionNo?: number
  recipeVersionStatus?: string
  bound: boolean
}

export interface ActualOverride {
  materialName: string
  actualQuantity: number
}

export interface BackflushPayload {
  taskId: number
  overrides?: ActualOverride[]
  remark?: string
}

export interface BackflushResult {
  taskId: number
  taskNo: string
  recipeVersionId: number
  recipeVersionNo: number
  recipeName: string
  taskVolume: number
  issues: IssueItem[]
}

export interface LossPayload {
  batchId: number
  quantity: number
  occurredAt?: string
  reason?: string
}

// ---------- 盘点与退货 ----------

export interface StocktakeItem {
  id: number
  siteId: number
  stocktakeNo: string
  batchId: number
  batchNo: string
  materialId: number
  materialName?: string
  unit?: string
  bookQuantity: number
  countedQuantity: number
  diffQuantity: number
  result: string
  stocktakeDate: string
  remark?: string
  createdAt?: string
}

export interface StocktakeCreatePayload {
  batchId: number
  countedQuantity: number
  stocktakeDate: string
  remark?: string
}

export interface ReturnItem {
  id: number
  siteId: number
  returnNo: string
  batchId: number
  batchNo: string
  materialId: number
  materialName?: string
  unit?: string
  supplierId: number
  supplierName?: string
  quantity: number
  reason?: string
  returnTime: string
  remark?: string
  createdAt?: string
}

export interface ReturnCreatePayload {
  batchId: number
  quantity?: number
  reason?: string
  returnTime?: string
  remark?: string
}

// ---------- API：档案 ----------

export function fetchSuppliers(params: Record<string, unknown>): Promise<PageResult<SupplierItem>> {
  return get<PageResult<SupplierItem>>('/m4/suppliers', params)
}
export function fetchSupplierOptions(): Promise<SupplierOption[]> {
  return get<SupplierOption[]>('/m4/suppliers/options')
}
export function createSupplier(data: SupplierSavePayload): Promise<SupplierItem> {
  return post<SupplierItem>('/m4/suppliers', data)
}
export function updateSupplier(id: number, data: SupplierSavePayload): Promise<SupplierItem> {
  return put<SupplierItem>(`/m4/suppliers/${id}`, data)
}

export function fetchMaterials(params: Record<string, unknown>): Promise<PageResult<MaterialItem>> {
  return get<PageResult<MaterialItem>>('/m4/materials', params)
}
export function fetchMaterialOptions(): Promise<MaterialOption[]> {
  return get<MaterialOption[]>('/m4/materials/options')
}
export function createMaterial(data: MaterialSavePayload): Promise<MaterialItem> {
  return post<MaterialItem>('/m4/materials', data)
}
export function updateMaterial(id: number, data: MaterialSavePayload): Promise<MaterialItem> {
  return put<MaterialItem>(`/m4/materials/${id}`, data)
}

// ---------- API：采购与到货 ----------

export function fetchPurchaseOrders(params: Record<string, unknown>): Promise<PageResult<PurchaseItem>> {
  return get<PageResult<PurchaseItem>>('/m4/purchase-orders', params)
}
export function createPurchaseOrder(data: PurchaseSavePayload): Promise<PurchaseItem> {
  return post<PurchaseItem>('/m4/purchase-orders', data)
}
export function updatePurchaseOrder(id: number, data: PurchaseSavePayload): Promise<PurchaseItem> {
  return put<PurchaseItem>(`/m4/purchase-orders/${id}`, data)
}
export function confirmPurchaseOrder(id: number): Promise<PurchaseItem> {
  return post<PurchaseItem>(`/m4/purchase-orders/${id}/confirm`)
}
export function completePurchaseOrder(id: number): Promise<PurchaseItem> {
  return post<PurchaseItem>(`/m4/purchase-orders/${id}/complete`)
}
export function cancelPurchaseOrder(id: number): Promise<PurchaseItem> {
  return post<PurchaseItem>(`/m4/purchase-orders/${id}/cancel`)
}

export function fetchAppointments(params: Record<string, unknown>): Promise<PageResult<AppointmentItem>> {
  return get<PageResult<AppointmentItem>>('/m4/arrival-appointments', params)
}
export function createAppointment(data: AppointmentSavePayload): Promise<AppointmentItem> {
  return post<AppointmentItem>('/m4/arrival-appointments', data)
}
export function cancelAppointment(id: number): Promise<AppointmentItem> {
  return post<AppointmentItem>(`/m4/arrival-appointments/${id}/cancel`)
}

// ---------- API：过磅、检验与入库 ----------

export function fetchWeighbills(params: Record<string, unknown>): Promise<PageResult<WeighItem>> {
  return get<PageResult<WeighItem>>('/m4/weighbills', params)
}
export function createWeighbill(data: WeighCreatePayload): Promise<WeighItem> {
  return post<WeighItem>('/m4/weighbills', data)
}
export function fetchWeighAdapters(): Promise<WeighAdapter[]> {
  return get<WeighAdapter[]>('/m4/weighbills/adapters')
}
export function readWeighbridge(source: string, data?: Record<string, unknown>): Promise<WeighReading> {
  return post<WeighReading>(`/m4/weighbills/read?source=${encodeURIComponent(source)}`, data || {})
}

export function fetchInspectionItems(status?: string): Promise<InspectionItemConfig[]> {
  return get<InspectionItemConfig[]>('/m4/inspection-items', status ? { status } : undefined)
}
export function createInspectionItem(data: InspectionItemSavePayload): Promise<InspectionItemConfig> {
  return post<InspectionItemConfig>('/m4/inspection-items', data)
}
export function updateInspectionItem(id: number, data: InspectionItemSavePayload): Promise<InspectionItemConfig> {
  return put<InspectionItemConfig>(`/m4/inspection-items/${id}`, data)
}
export function createInspection(data: InspectionCreatePayload): Promise<unknown> {
  return post('/m4/inspections', data)
}

export function fetchBatches(params: Record<string, unknown>): Promise<PageResult<BatchItem>> {
  return get<PageResult<BatchItem>>('/m4/batches', params)
}
export function inboundBatch(id: number): Promise<BatchItem> {
  return post<BatchItem>(`/m4/batches/${id}/inbound`)
}

// ---------- API：库存与领用 ----------

export function fetchStockSummary(params?: Record<string, unknown>): Promise<StockSummary[]> {
  return get<StockSummary[]>('/m4/inventory/summary', params)
}
export function fetchBatchStock(materialId: number): Promise<BatchStockItem[]> {
  return get<BatchStockItem[]>('/m4/inventory/batches', { materialId })
}
export function fetchLedger(params: Record<string, unknown>): Promise<PageResult<LedgerItem>> {
  return get<PageResult<LedgerItem>>('/m4/inventory/ledger', params)
}
export function fetchIssues(params: Record<string, unknown>): Promise<PageResult<IssueItem>> {
  return get<PageResult<IssueItem>>('/m4/inventory/issues', params)
}
export function createIssue(data: IssueCreatePayload): Promise<IssueItem> {
  return post<IssueItem>('/m4/inventory/issues', data)
}
export function fetchBackflushTasks(): Promise<BackflushTaskOption[]> {
  return get<BackflushTaskOption[]>('/m4/inventory/backflush-tasks')
}
export function executeBackflush(data: BackflushPayload): Promise<BackflushResult> {
  return post<BackflushResult>('/m4/inventory/backflush', data)
}
export function createLoss(data: LossPayload): Promise<void> {
  return post<void>('/m4/inventory/loss', data)
}

// ---------- API：盘点与退货 ----------

export function fetchStocktakes(params: Record<string, unknown>): Promise<PageResult<StocktakeItem>> {
  return get<PageResult<StocktakeItem>>('/m4/stocktakes', params)
}
export function createStocktake(data: StocktakeCreatePayload): Promise<StocktakeItem> {
  return post<StocktakeItem>('/m4/stocktakes', data)
}

export function fetchReturns(params: Record<string, unknown>): Promise<PageResult<ReturnItem>> {
  return get<PageResult<ReturnItem>>('/m4/returns', params)
}
export function createReturn(data: ReturnCreatePayload): Promise<ReturnItem> {
  return post<ReturnItem>('/m4/returns', data)
}
