import { get, post, put, type PageResult } from './request'

export interface RecipeItemPayload {
  materialName: string
  materialCode?: string
  materialType?: string
  theoreticalDosage: number
  moistureContent?: number
  lossRate?: number
  sortOrder?: number
  remark?: string
}

export interface RecipeItem {
  id: number
  materialName: string
  materialCode?: string
  materialType: string
  theoreticalDosage: number
  moistureContent: number
  lossRate: number
  sortOrder?: number
  remark?: string
}

export interface RecipeVersionOption {
  recipeId: number
  recipeCode: string
  recipeName: string
  versionId: number
  versionNo: number
  status: string
  strengthGrade: string
}

export interface RecipeVersion {
  id: number
  recipeId: number
  versionNo: number
  status: string
  changeNote?: string
  submittedBy?: number
  submittedAt?: string
  reviewedBy?: number
  reviewedAt?: string
  reviewComment?: string
  effectiveAt?: string
  expiredAt?: string
  remark?: string
  createdAt?: string
  items: RecipeItem[]
}

export interface RecipeItemInfo {
  id: number
  siteId: number
  code: string
  name: string
  strengthGrade: string
  slump?: string
  impermeabilityGrade?: string
  usageScenario?: string
  status: string
  remark?: string
  createdAt?: string
  latestVersionId?: number
  latestVersionNo?: number
  latestVersionStatus?: string
  effectiveVersionId?: number
  effectiveVersionNo?: number
}

export interface RecipeDetail {
  recipe: RecipeItemInfo
  versions: RecipeVersion[]
}

export interface RecipeOption {
  id: number
  code: string
  name: string
  strengthGrade: string
  slump?: string
  impermeabilityGrade?: string
}

export interface RecipeCreatePayload {
  siteId?: number
  code: string
  name: string
  strengthGrade: string
  slump?: string
  impermeabilityGrade?: string
  usageScenario?: string
  status: string
  remark?: string
  changeNote?: string
  items: RecipeItemPayload[]
}

export interface RecipeUpdatePayload {
  name: string
  strengthGrade: string
  slump?: string
  impermeabilityGrade?: string
  usageScenario?: string
  status: string
  remark?: string
}

export interface RecipeVersionUpdatePayload {
  changeNote?: string
  remark?: string
  items: RecipeItemPayload[]
}

export interface RecipeVersionCreatePayload {
  changeNote?: string
  remark?: string
  items?: RecipeItemPayload[]
}

export interface TrialItem {
  id: number
  siteId: number
  trialNo: string
  recipeId: number
  recipeCode?: string
  recipeName?: string
  versionId: number
  versionNo?: number
  strengthGrade?: string
  trialDate: string
  materialBatches?: string
  slump?: string
  strength7d?: number
  strength28d?: number
  conclusion: string
  remark?: string
  createdAt?: string
  updatedAt?: string
}

export interface TrialCreatePayload {
  recipeId?: number
  versionId?: number
  trialDate: string
  materialBatches?: string
  remark?: string
}

export interface TrialConclusionPayload {
  slump?: string
  strength7d?: number
  strength28d?: number
  conclusion: string
  remark?: string
}

export interface MaterialPriceItem {
  id: number
  siteId: number
  materialName: string
  materialCode?: string
  materialType: string
  unitPrice: number
  status: string
  remark?: string
  createdAt?: string
  updatedAt?: string
}

export interface MaterialPricePayload {
  siteId?: number
  materialName: string
  materialCode?: string
  materialType?: string
  unitPrice: number
  status: string
  remark?: string
}

export interface MoistureOverride {
  materialName: string
  moistureContent: number
}

export interface ConversionPayload {
  volume: number
  moistureOverrides?: MoistureOverride[]
}

export interface ConversionItem {
  materialName: string
  materialType: string
  theoreticalDosage: number
  moistureContent: number
  lossRate: number
  constructionDosage: number
  dosageWithLoss: number
  totalDosage: number
  unitPrice?: number | null
  costPerM3?: number | null
}

export interface ConversionResult {
  versionId: number
  recipeId: number
  recipeCode: string
  recipeName: string
  versionNo: number
  strengthGrade: string
  volume: number
  items: ConversionItem[]
  totalCostPerM3: number
  totalCost: number
  missingPriceMaterials: string[]
}

export interface CostItem {
  materialName: string
  materialType: string
  dosageWithLossPerM3: number
  unitPrice?: number | null
  costPerM3?: number | null
}

export interface CostResult {
  versionId: number
  recipeId: number
  recipeCode: string
  recipeName: string
  versionNo: number
  strengthGrade: string
  totalCostPerM3: number
  items: CostItem[]
  missingPriceMaterials: string[]
}

export function fetchRecipes(params: Record<string, unknown>): Promise<PageResult<RecipeItemInfo>> {
  return get<PageResult<RecipeItemInfo>>('/m3/recipes', params)
}
export function fetchRecipeOptions(): Promise<RecipeOption[]> {
  return get<RecipeOption[]>('/m3/recipes/options')
}
export function fetchRecipeDetail(id: number): Promise<RecipeDetail> {
  return get<RecipeDetail>(`/m3/recipes/${id}`)
}
export function createRecipe(data: RecipeCreatePayload): Promise<RecipeDetail> {
  return post<RecipeDetail>('/m3/recipes', data)
}
export function updateRecipe(id: number, data: RecipeUpdatePayload): Promise<RecipeDetail> {
  return put<RecipeDetail>(`/m3/recipes/${id}`, data)
}
export function createRecipeVersion(id: number, data: RecipeVersionCreatePayload): Promise<RecipeDetail> {
  return post<RecipeDetail>(`/m3/recipes/${id}/versions`, data)
}
export function updateRecipeVersion(versionId: number, data: RecipeVersionUpdatePayload): Promise<RecipeDetail> {
  return put<RecipeDetail>(`/m3/recipe-versions/${versionId}`, data)
}
export function submitRecipeVersion(versionId: number): Promise<RecipeDetail> {
  return post<RecipeDetail>(`/m3/recipe-versions/${versionId}/submit`)
}
export function approveRecipeVersion(versionId: number, comment?: string): Promise<RecipeDetail> {
  return post<RecipeDetail>(`/m3/recipe-versions/${versionId}/approve`, { comment })
}
export function rejectRecipeVersion(versionId: number, comment?: string): Promise<RecipeDetail> {
  return post<RecipeDetail>(`/m3/recipe-versions/${versionId}/reject`, { comment })
}
export function expireRecipeVersion(versionId: number): Promise<RecipeDetail> {
  return post<RecipeDetail>(`/m3/recipe-versions/${versionId}/expire`)
}

export function fetchTrials(params: Record<string, unknown>): Promise<PageResult<TrialItem>> {
  return get<PageResult<TrialItem>>('/m3/trials', params)
}
export function createTrial(data: TrialCreatePayload): Promise<TrialItem> {
  return post<TrialItem>('/m3/trials', data)
}
export function recordTrialConclusion(id: number, data: TrialConclusionPayload): Promise<TrialItem> {
  return post<TrialItem>(`/m3/trials/${id}/conclusion`, data)
}

export function fetchMaterialPrices(params: Record<string, unknown>): Promise<PageResult<MaterialPriceItem>> {
  return get<PageResult<MaterialPriceItem>>('/m3/material-prices', params)
}
export function createMaterialPrice(data: MaterialPricePayload): Promise<MaterialPriceItem> {
  return post<MaterialPriceItem>('/m3/material-prices', data)
}
export function updateMaterialPrice(id: number, data: MaterialPricePayload): Promise<MaterialPriceItem> {
  return put<MaterialPriceItem>(`/m3/material-prices/${id}`, data)
}

export function fetchRecipeVersionOptions(): Promise<RecipeVersionOption[]> {
  return get<RecipeVersionOption[]>('/m3/recipe-versions/options')
}

export function convertRecipe(versionId: number, data: ConversionPayload): Promise<ConversionResult> {
  return post<ConversionResult>(`/m3/conversion/${versionId}`, data)
}
export function fetchRecipeCost(versionId: number): Promise<CostResult> {
  return get<CostResult>(`/m3/conversion/${versionId}/cost`)
}
