/** 后端统一响应包装 */
export interface R<T> {
  code: number
  msg: string
  data: T
}

/** 分页结果 */
export interface PageResult<T> {
  pageNum: number
  pageSize: number
  total: number
  list: T[]
}

/** 平台用户 */
export interface PlatformUser {
  id: number
  username: string
  roleKey: string
  status: string
  createTime: string
}

export interface PlatformLoginResult {
  token: string
  platformUser: PlatformUser
}

/** 商家入驻申请 */
export interface MerchantApply {
  id: number
  applyNo: string
  merchantName: string
  contactName: string
  contactPhone: string
  username: string
  licenseNo: string
  licenseImage: string
  status: string
  auditRemark: string
  auditTime: string | null
  createTime: string
}

/** 商品（平台审核列表） */
export interface ProductMerchant {
  id: number
  name: string
  subtitle: string
  mainImage: string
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

export interface ProductSku {
  id: number
  skuCode: string
  specJson: Record<string, string> | null
  specText: string
  price: number
  stock: number
  availableStock: number
  status: string
}

export interface ProductImage {
  url: string
  objectKey: string
  storageType: string
  sort: number
}

export interface StoreSimple {
  id: number
  storeName: string
  logo?: string
}

/** 商品详情（平台审核） */
export interface ProductDetail extends ProductMerchant {
  merchantId: number
  detailHtml: string
  auditRemark: string
  auditTime: string | null
  onSaleTime: string | null
  images: ProductImage[]
  skus: ProductSku[]
  store: StoreSimple | null
}

/** 分类树节点 */
export interface Category {
  id: number
  parentId: number
  name: string
  level: number
  path: string
  icon: string
  sort: number
  status: string
  children: Category[]
}
