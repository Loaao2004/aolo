export const config = {
  baseUrl: process.env.AOLO_BASE_URL ?? 'http://127.0.0.1:8082',
  write: process.argv.includes('--write') || process.env.AOLO_API_WRITE === '1',
  reportPath: process.env.AOLO_API_REPORT ?? '.tmp/api-report.json',
  accounts: {
    platformAdmin: { username: 'admin', password: 'admin123' },
    merchantAdmin: { username: 'merchant01', password: '123456' },
    merchantManager: { username: 'mgr01', password: '123456' },
    merchantStaff: { username: 'sub01', password: '123456' },
    buyer: { username: 'buyer01', password: '123456' },
    writeBuyer: { username: 'wbqa01', password: '123456', addressId: 6 },
  },
  trade: {
    skuId: 5,
    quantity: 1,
    remark: 'API 自动化回归订单',
  },
};
