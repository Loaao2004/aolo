export interface R<T> {
  code: number
  msg: string
  data: T
}

export interface MerchantUser {
  id: number
  merchantId: number
  merchantName: string
  username: string
  roleKey: string
  status: string
  permissions?: string[]
  createTime: string
}

export interface LoginResult {
  token: string
  merchantUser: MerchantUser
  merchantId: number
  roleKey: string
  hasStore: boolean
  permissions: string[]
}

export interface StoreInfo {
  id: number
  merchantId: number
  storeName: string
  logo?: string | null
  description?: string | null
  shippingFee?: number | null
  freeShippingThreshold?: number | null
  status: string
  createTime: string
  updateTime: string
}

export interface ApplyResult {
  applyNo: string
  status: string
}

export interface ApplyPayload {
  merchantName: string
  contactName: string
  contactPhone: string
  username: string
  password: string
  licenseNo?: string
  licenseImage?: string
}
