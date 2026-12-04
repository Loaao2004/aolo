import { request } from './request'
import type { Category, CategorySampleProduct } from './types'

export function getCategoryTree() {
  return request<Category[]>({ url: '/platform/categories/tree' })
}

export function getCategorySampleProduct(id: number) {
  return request<CategorySampleProduct | null>({ url: `/platform/categories/${id}/sample-product` })
}

export interface CategoryCreatePayload {
  parentId?: number
  name: string
  icon?: string
  sort?: number
}

export function createCategory(data: CategoryCreatePayload) {
  return request<{ id: number }>({ url: '/platform/categories', method: 'post', data })
}

export interface CategoryUpdatePayload {
  name?: string
  icon?: string
  sort?: number
  status?: string
}

export function updateCategory(id: number, data: CategoryUpdatePayload) {
  return request<void>({ url: `/platform/categories/${id}`, method: 'put', data })
}

export function updateCategoryStatus(id: number, status: 'NORMAL' | 'DISABLED') {
  return request<void>({ url: `/platform/categories/${id}/status`, method: 'put', data: { status } })
}

export function deleteCategory(id: number) {
  return request<void>({ url: `/platform/categories/${id}`, method: 'delete' })
}
