import { get, post, put, type PageResult } from './request'

export interface CustomerOption {
  id: number
  code: string
  name: string
}

export interface CustomerItem {
  id: number
  siteId: number
  code: string
  name: string
  contactName?: string
  contactPhone?: string
  settlementMethod?: string
  status: string
  remark?: string
  createdAt?: string
}

export interface CustomerPayload {
  siteId?: number
  code: string
  name: string
  contactName?: string
  contactPhone?: string
  settlementMethod?: string
  status: string
  remark?: string
}

export interface ConstructionSiteOption {
  id: number
  customerId: number
  code: string
  name: string
  address?: string
}

export interface ConstructionSiteItem {
  id: number
  siteId: number
  customerId: number
  customerName?: string
  code: string
  name: string
  address?: string
  contactName?: string
  contactPhone?: string
  pouringConditions?: string
  status: string
  remark?: string
  createdAt?: string
}

export interface ConstructionSitePayload {
  customerId?: number
  code: string
  name: string
  address?: string
  contactName?: string
  contactPhone?: string
  pouringConditions?: string
  status: string
  remark?: string
}

export interface PriceItemPayload {
  strengthGrade: string
  unitPrice: number
  remark?: string
}

export interface PriceItem {
  id: number
  strengthGrade: string
  unitPrice: number
  remark?: string
}

export interface PriceVersion {
  id: number
  versionNo: number
  effectiveFrom?: string
  effectiveTo?: string
  status: string
  changeType: string
  adjustmentId?: number
  remark?: string
  createdAt?: string
  items: PriceItem[]
}

export interface PriceAdjustment {
  id: number
  adjustmentNo: string
  effectiveDate: string
  reason?: string
  remark?: string
  createdAt?: string
}

export interface ContractItem {
  id: number
  siteId: number
  customerId: number
  customerName?: string
  contractNo: string
  name: string
  totalVolume: number
  settlementMethod?: string
  startDate?: string
  endDate?: string
  status: string
  remark?: string
  createdAt?: string
}

export interface ContractDetail {
  contract: ContractItem
  priceVersions: PriceVersion[]
  adjustments: PriceAdjustment[]
}

export interface ContractPayload {
  customerId?: number
  contractNo: string
  name: string
  totalVolume: number
  settlementMethod?: string
  startDate?: string
  endDate?: string
  remark?: string
  initialPrices: PriceItemPayload[]
}

export interface ContractUpdatePayload {
  name: string
  totalVolume: number
  settlementMethod?: string
  startDate?: string
  endDate?: string
  remark?: string
}

export interface PriceAdjustmentPayload {
  adjustmentNo?: string
  effectiveDate: string
  reason?: string
  remark?: string
  items: PriceItemPayload[]
}

export interface OrderItem {
  id: number
  siteId: number
  orderNo: string
  customerId: number
  customerName?: string
  constructionSiteId: number
  constructionSiteName?: string
  contractId?: number
  contractNo?: string
  strengthGrade: string
  volume: number
  pouringTime: string
  slump?: string
  pumpMethod?: string
  specialRequirements?: string
  status: string
  remark?: string
  createdAt?: string
}

export interface OrderPayload {
  orderNo?: string
  customerId?: number
  constructionSiteId?: number
  contractId?: number
  strengthGrade: string
  volume: number
  pouringTime: string
  slump?: string
  pumpMethod?: string
  specialRequirements?: string
  remark?: string
}

export interface OrderChangePayload {
  changeType: string
  volume?: number
  pouringTime?: string
  reason?: string
}

export interface OrderChangeLog {
  id: number
  orderId: number
  changeType: string
  fieldName?: string
  oldValue?: string
  newValue?: string
  reason?: string
  operatorId?: number
  operatorName?: string
  createdAt: string
}

export interface StatusSummary {
  status: string
  count: number
  totalVolume: number
}

export interface SiteSummary {
  constructionSiteId: number
  constructionSiteName?: string
  count: number
  totalVolume: number
}

export interface DateSummary {
  date: string
  count: number
  totalVolume: number
}

export interface OrderDashboard {
  totalCount: number
  totalVolume: number
  statusSummary: StatusSummary[]
  siteSummary: SiteSummary[]
  dateSummary: DateSummary[]
}

export interface PaymentItem {
  id: number
  siteId: number
  customerId: number
  customerName?: string
  contractId?: number
  contractNo?: string
  orderId?: number
  orderNo?: string
  amount: number
  paymentDate: string
  paymentMethod?: string
  referenceNo?: string
  remark?: string
  createdAt?: string
}

export interface PaymentPayload {
  customerId?: number
  contractId?: number
  orderId?: number
  amount: number
  paymentDate: string
  paymentMethod?: string
  referenceNo?: string
  remark?: string
}

// 客户与工地
export function fetchCustomers(params: Record<string, unknown>): Promise<PageResult<CustomerItem>> {
  return get<PageResult<CustomerItem>>('/m1/customers', params)
}
export function fetchCustomerOptions(): Promise<CustomerOption[]> {
  return get<CustomerOption[]>('/m1/customers/options')
}
export function createCustomer(data: CustomerPayload): Promise<CustomerItem> {
  return post<CustomerItem>('/m1/customers', data)
}
export function updateCustomer(id: number, data: CustomerPayload): Promise<CustomerItem> {
  return put<CustomerItem>(`/m1/customers/${id}`, data)
}
export function fetchConstructionSites(params: Record<string, unknown>): Promise<PageResult<ConstructionSiteItem>> {
  return get<PageResult<ConstructionSiteItem>>('/m1/construction-sites', params)
}
export function fetchConstructionSiteOptions(customerId?: number): Promise<ConstructionSiteOption[]> {
  return get<ConstructionSiteOption[]>('/m1/construction-sites/options', { customerId })
}
export function createConstructionSite(data: ConstructionSitePayload): Promise<ConstructionSiteItem> {
  return post<ConstructionSiteItem>('/m1/construction-sites', data)
}
export function updateConstructionSite(id: number, data: ConstructionSitePayload): Promise<ConstructionSiteItem> {
  return put<ConstructionSiteItem>(`/m1/construction-sites/${id}`, data)
}

// 合同与价格
export function fetchContracts(params: Record<string, unknown>): Promise<PageResult<ContractItem>> {
  return get<PageResult<ContractItem>>('/m1/contracts', params)
}
export function fetchContractDetail(id: number): Promise<ContractDetail> {
  return get<ContractDetail>(`/m1/contracts/${id}`)
}
export function createContract(data: ContractPayload): Promise<ContractDetail> {
  return post<ContractDetail>('/m1/contracts', data)
}
export function updateContract(id: number, data: ContractUpdatePayload): Promise<ContractDetail> {
  return put<ContractDetail>(`/m1/contracts/${id}`, data)
}
export function priceAdjustContract(id: number, data: PriceAdjustmentPayload): Promise<ContractDetail> {
  return post<ContractDetail>(`/m1/contracts/${id}/price-adjustments`, data)
}
export function activateContract(id: number): Promise<ContractDetail> {
  return post<ContractDetail>(`/m1/contracts/${id}/activate`)
}
export function invalidateContract(id: number): Promise<ContractDetail> {
  return post<ContractDetail>(`/m1/contracts/${id}/invalidate`)
}

// 要货订单
export function fetchOrders(params: Record<string, unknown>): Promise<PageResult<OrderItem>> {
  return get<PageResult<OrderItem>>('/m1/orders', params)
}
export function fetchOrder(id: number): Promise<OrderItem> {
  return get<OrderItem>(`/m1/orders/${id}`)
}
export function fetchOrderChanges(id: number): Promise<OrderChangeLog[]> {
  return get<OrderChangeLog[]>(`/m1/orders/${id}/changes`)
}
export function createOrder(data: OrderPayload): Promise<OrderItem> {
  return post<OrderItem>('/m1/orders', data)
}
export function updateOrder(id: number, data: OrderPayload): Promise<OrderItem> {
  return put<OrderItem>(`/m1/orders/${id}`, data)
}
export function confirmOrder(id: number): Promise<OrderItem> {
  return post<OrderItem>(`/m1/orders/${id}/confirm`)
}
export function startOrder(id: number): Promise<OrderItem> {
  return post<OrderItem>(`/m1/orders/${id}/start`)
}
export function completeOrder(id: number): Promise<OrderItem> {
  return post<OrderItem>(`/m1/orders/${id}/complete`)
}
export function changeOrder(id: number, data: OrderChangePayload): Promise<OrderItem> {
  return post<OrderItem>(`/m1/orders/${id}/changes`, data)
}
export function voidOrder(id: number, reason?: string): Promise<OrderItem> {
  return post<OrderItem>(`/m1/orders/${id}/void`, { reason })
}
export function fetchOrderDashboard(params: Record<string, unknown>): Promise<OrderDashboard> {
  return get<OrderDashboard>('/m1/order-dashboard', params)
}

// 回款登记
export function fetchPayments(params: Record<string, unknown>): Promise<PageResult<PaymentItem>> {
  return get<PageResult<PaymentItem>>('/m1/payments', params)
}
export function createPayment(data: PaymentPayload): Promise<PaymentItem> {
  return post<PaymentItem>('/m1/payments', data)
}
