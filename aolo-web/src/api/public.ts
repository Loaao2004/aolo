import { request } from './request'
import type { Category, HomeData, PageResult, ProductCard, ProductDetail, StoreInfo } from './types'

export function getHome() {
  return request<HomeData>({ url: '/public/home', method: 'get' })
}

export function getCategoryTree() {
  return request<Category[]>({ url: '/public/categories/tree', method: 'get' })
}

export interface ProductQuery {
  keyword?: string
  categoryId?: number
  minPrice?: number
  maxPrice?: number
  sort?: string
  pageNum?: number
  pageSize?: number
}

export function getProducts(params: ProductQuery) {
  return request<PageResult<ProductCard>>({ url: '/public/products', method: 'get', params })
}

export function getProduct(id: number | string) {
  return request<ProductDetail>({ url: `/public/products/${id}`, method: 'get' })
}

export function getStore(id: number | string) {
  return request<StoreInfo>({ url: `/public/stores/${id}`, method: 'get' })
}

export function getStoreProducts(id: number | string, params: ProductQuery) {
  return request<PageResult<ProductCard>>({ url: `/public/stores/${id}/products`, method: 'get', params })
}
