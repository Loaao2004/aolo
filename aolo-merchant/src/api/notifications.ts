import { listProducts } from './products'
import { listMerchantOrders } from './orders'

export interface TodoCounts {
  pendingProducts: number
  toShipOrders: number
  total: number
}

export async function getTodoCounts(): Promise<TodoCounts> {
  const [products, orders] = await Promise.all([
    listProducts({ auditStatus: 'PENDING', pageNum: 1, pageSize: 1 }),
    listMerchantOrders({ status: 'TO_SHIP', pageNum: 1, pageSize: 1 }),
  ])
  const pendingProducts = products.total || 0
  const toShipOrders = orders.total || 0
  return { pendingProducts, toShipOrders, total: pendingProducts + toShipOrders }
}
