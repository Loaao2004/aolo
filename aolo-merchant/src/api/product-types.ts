export interface CategoryNode {
  id: number
  parentId: number
  name: string
  level: number
  path: string
  icon?: string | null
  sort: number
  status: string
  children?: CategoryNode[] | null
}

export interface ProductMerchant {
  id: number
  name: string
  subtitle?: string | null
  mainImage?: string | null
  minPrice: number
  maxPrice: number
  auditStatus: string
  saleStatus: string
  categoryId: number
  storeId: number
  storeName: string
  createTime: string
  updateTime: string
}

export interface ProductImage {
  url: string
  objectKey?: string | null
  storageType?: string | null
  sort?: number
}

export interface ProductSku {
  id?: number
  skuCode: string
  specJson?: Record<string, string> | null
  specText?: string | null
  price: number
  stock: number
  status?: string
  availableStock?: number
}

export interface ProductDetail {
  id: number
  storeId: number
  merchantId: number
  categoryId: number
  name: string
  subtitle?: string | null
  mainImage?: string | null
  detailHtml?: string | null
  minPrice: number
  maxPrice: number
  auditStatus: string
  auditRemark?: string | null
  auditTime?: string | null
  saleStatus: string
  onSaleTime?: string | null
  createTime: string
  updateTime: string
  images?: ProductImage[]
  skus: ProductSku[]
}

export interface ProductSavePayload {
  name: string
  subtitle?: string
  categoryId: number
  mainImage?: string
  detailHtml?: string
  images?: ProductImage[]
  skus: Array<{ id?: number; skuCode: string; specJson?: Record<string, string>; specText?: string; price: number; stock: number }>
}

export interface PageResult<T> {
  pageNum: number
  pageSize: number
  total: number
  list: T[]
}

export interface FileUploadResult {
  url: string
  objectKey: string
  storageType: string
}
