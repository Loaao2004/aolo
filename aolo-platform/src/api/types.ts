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

/** 平台菜单（RBAC 动态侧栏） */
export interface PlatformMenu {
  id: number
  parentId: number
  menuKey: string
  name: string
  path: string
  permission: string
  type: string
  icon: string
  sortOrder: number
  status: string
}

/** 平台用户 */
export interface PlatformUser {
  id: number
  username: string
  roleKey: string
  roleName?: string
  status: string
  createTime: string
}

export interface PlatformLoginResult {
  token: string
  platformUser: PlatformUser
  permissions: string[]
  menus: PlatformMenu[]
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

export interface CategorySampleProduct {
  productId: number
  productName: string
  mainImage?: string | null
  storeId?: number | null
  storeName?: string | null
  merchantId?: number | null
  merchantName?: string | null
}

/** 平台商家账号 */
export interface MerchantAccount {
  id: number
  merchantNo: string
  merchantName: string
  contactName: string
  contactPhone: string
  licenseNo: string
  licenseImage: string
  status: string
  auditRemark: string
  auditTime: string | null
  storeId: number | null
  storeName: string | null
  createTime: string
}

/** 平台订单（列表行） */
export interface PlatformOrder {
  id: number
  orderNo: string
  memberId: number
  totalAmount: number
  shippingFee: number
  payAmount: number
  status: string
  payTime: string | null
  closeTime: string | null
  receiverName: string
  receiverPhone: string
  receiverAddress: string
  remark: string
  createTime: string
}

export interface OrderItemLine {
  productId: number
  skuId: number
  productName: string
  skuSpec: string
  productImage: string
  price: number
  quantity: number
  totalAmount: number
}

export interface PlatformSubOrder {
  id: number
  subOrderNo: string
  storeId: number
  storeName: string
  status: string
  totalAmount: number
  payAmount: number
  logisticsCompany: string
  logisticsNo: string
  shipTime: string | null
  receiveTime: string | null
  items: OrderItemLine[]
}

/** 平台订单详情 */
export interface PlatformOrderDetail extends PlatformOrder {
  expireTime: string | null
  subs: PlatformSubOrder[]
}

/** 佣金规则 */
export interface CommissionRule {
  rate: number
  status: string
  effectiveTime: string
}

/** 佣金记录 */
export interface CommissionRecord {
  id: number
  orderSubId: number
  orderSubNo: string
  merchantId: number
  storeId: number
  storeName: string
  orderAmount: number
  rate: number
  commissionAmount: number
  status: string
  settleTime: string | null
  createTime: string
}
