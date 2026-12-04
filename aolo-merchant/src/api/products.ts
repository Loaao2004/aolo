import { request } from './request'
import type {
  CategoryNode, FileUploadResult, PageResult, ProductDetail, ProductMerchant, ProductSavePayload,
} from './product-types'

export function listProducts(params: {
  auditStatus?: string
  saleStatus?: string
  keyword?: string
  pageNum?: number
  pageSize?: number
}) {
  return request<PageResult<ProductMerchant>>({ url: '/merchant/products', method: 'get', params })
}

export function getProduct(id: number) {
  return request<ProductDetail>({ url: `/merchant/products/${id}`, method: 'get' })
}

export function createProduct(data: ProductSavePayload) {
  return request<{ productId: number }>({ url: '/merchant/products', method: 'post', data })
}

export function updateProduct(id: number, data: ProductSavePayload) {
  return request<{ productId: number }>({ url: `/merchant/products/${id}`, method: 'put', data })
}

export function deleteProduct(id: number) {
  return request<void>({ url: `/merchant/products/${id}`, method: 'delete' })
}

export function submitAudit(id: number) {
  return request<void>({ url: `/merchant/products/${id}/submit-audit`, method: 'post' })
}

export function putOnSale(id: number) {
  return request<void>({ url: `/merchant/products/${id}/on-sale`, method: 'post' })
}

export function putOffShelf(id: number) {
  return request<void>({ url: `/merchant/products/${id}/off-shelf`, method: 'post' })
}

export function uploadImage(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request<FileUploadResult>({
    url: '/merchant/files/upload',
    method: 'post',
    data: form,
    params: { bizType: 'product' },
  })
}

export function getCategoryTree() {
  return request<CategoryNode[]>({ url: '/public/categories/tree', method: 'get' })
}

export interface CategoryOption {
  id: number
  label: string
  level: number
}

export function flattenLeaves(nodes: CategoryNode[], parents: string[] = []): CategoryOption[] {
  const out: CategoryOption[] = []
  for (const node of nodes) {
    if (!node.children || node.children.length === 0) {
      out.push({ id: node.id, label: [...parents, node.name].join(' / '), level: node.level })
    } else {
      out.push(...flattenLeaves(node.children, [...parents, node.name]))
    }
  }
  return out
}

export const AUDIT_LABEL: Record<string, string> = {
  DRAFT: '草稿',
  PENDING: '待审核',
  APPROVED: '已通过',
  REJECTED: '已驳回',
}

export const SALE_LABEL: Record<string, string> = {
  ON_SALE: '在售',
  OFF_SHELF: '已下架',
  OFF_SALE: '已下架',
}
