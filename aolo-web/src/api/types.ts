export interface R<T> {
  code: number
  msg: string
  data: T
}

export interface PageResult<T> {
  pageNum: number
  pageSize: number
  total: number
  list: T[]
}

export interface PageQuery {
  pageNum?: number
  pageSize?: number
}

export interface Category {
  id: number
  parentId: number
  name: string
  level: number
  path: string
  icon?: string | null
  sort: number
  status: string
  children?: Category[]
}

export interface ProductCard {
  id: number
  name: string
  subtitle?: string | null
  mainImage?: string | null
  minPrice: number
  maxPrice: number
  storeId: number
  storeName: string
  onSaleTime?: string | null
}

export interface ProductImage {
  url: string
  objectKey?: string
  storageType?: string
  sort?: number
}

export interface ProductSku {
  id: number
  skuCode: string
  specJson: Record<string, string> | string
  specText?: string | null
  price: number
  stock: number
  availableStock: number
  status: string
}

export interface StoreInfo {
  id: number
  storeName: string
  logo?: string | null
  description?: string | null
  status: string
}

export interface ProductDetail extends ProductCard {
  categoryId: number
  merchantId: number
  detailHtml?: string | null
  images: ProductImage[]
  skus: ProductSku[]
  store: StoreInfo
}

export interface HomeData {
  banners: { id?: number; image: string; link?: string | null }[]
  categoryTree: Category[]
  latestProducts: ProductCard[]
}

export interface MemberUser {
  id: number
  username: string
  nickname?: string | null
  phone?: string | null
  avatar?: string | null
  status?: string
  createTime?: string
}

export interface LoginResult {
  token: string
  member: MemberUser
}

export interface CartItem {
  id: number
  storeId: number
  productId: number
  skuId: number
  productName: string
  mainImage?: string | null
  skuCode: string
  specJson: Record<string, string> | string
  specText?: string | null
  price: number
  quantity: number
  availableStock: number
  subtotal: number
  checked: boolean
  invalid: boolean
  invalidReason?: string | null
}

export interface CartStore {
  storeId: number
  storeName: string
  storeStatus: string
  items: CartItem[]
  checkedAmount: number
  allChecked: boolean
}

export interface Cart {
  stores: CartStore[]
  itemCount: number
  totalQuantity: number
  checkedQuantity: number
  checkedAmount: number
  allChecked: boolean
}

export interface Address {
  id: number
  receiverName: string
  receiverPhone: string
  province: string
  city: string
  district: string
  detailAddress: string
  isDefault: boolean
  createTime?: string
  updateTime?: string
}

export interface AddressForm {
  receiverName: string
  receiverPhone: string
  province: string
  city: string
  district: string
  detailAddress: string
  isDefault?: boolean
}

export interface PreviewGroup {
  storeId: number
  storeName: string
  items: CartItem[]
  totalAmount: number
  shippingFee: number
  payAmount: number
}

export interface CheckoutPreview {
  groups: PreviewGroup[]
  totalAmount: number
  shippingFee: number
  discountAmount?: number | null
  payAmount: number
  memberCouponId?: number | null
  couponName?: string | null
  defaultAddressId?: number | null
  addresses: Address[]
}

export interface OrderItem {
  id: number
  productId: number
  skuId: number
  productName: string
  skuSpec?: string | null
  productImage?: string | null
  price: number
  quantity: number
  totalAmount: number
}

export interface SubOrder {
  id: number
  subOrderNo: string
  storeId: number
  storeName: string
  status: string
  totalAmount: number
  shippingFee?: number | null
  payAmount: number
  logisticsCompany?: string | null
  logisticsNo?: string | null
  shipTime?: string | null
  receiveTime?: string | null
  items: OrderItem[]
}

export interface Order {
  id: number
  orderNo: string
  status: string
  totalAmount: number
  shippingFee: number
  payAmount: number
  discountAmount?: number | null
  createTime: string
  payTime?: string | null
  closeTime?: string | null
  expireTime?: string | null
  subs: SubOrder[]
}

export interface OrderDetail extends Order {
  receiverName: string
  receiverPhone: string
  receiverAddress: string
  remark?: string | null
}

export interface PaymentChannel {
  code: string
  name: string
  enabled: boolean
}

export interface PaymentInfo {
  orderNo: string
  amount: number
  expireTime?: string | null
  status: string
  channels: PaymentChannel[]
}

export interface PaymentCreateResult {
  paymentNo: string
  channel: string
  payUrl?: string | null
  status?: string
}

export interface PaymentStatus {
  status: string
  paymentNo?: string
  payTime?: string | null
}
