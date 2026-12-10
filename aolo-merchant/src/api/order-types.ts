export interface OrderItem {
  productId: number
  skuId: number
  productName: string
  skuSpec?: string | null
  productImage?: string | null
  price: number
  quantity: number
  totalAmount: number
}

export interface MerchantOrder {
  id: number
  subOrderNo: string
  mainOrderNo: string
  storeId: number
  storeName: string
  status: string
  totalAmount: number
  shippingFee?: number | null
  payAmount: number
  receiverName: string
  receiverPhone: string
  receiverAddress: string
  remark?: string | null
  createTime: string
  payTime?: string | null
  shipTime?: string | null
  receiveTime?: string | null
  logisticsCompany?: string | null
  logisticsNo?: string | null
  afterSaleId?: number | null
  afterSaleNo?: string | null
  afterSaleType?: string | null
  afterSaleStatus?: string | null
  afterSaleReason?: string | null
  shippingBlocked?: boolean | null
  items: OrderItem[]
}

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
  settleTime?: string | null
  createTime: string
}
