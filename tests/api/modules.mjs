import {
  assert,
  expectCode,
  expectHttp,
  login,
  loginBuyer,
  loginMerchant,
  request,
  uuid,
} from './lib.mjs';
import { config } from './config.mjs';

export async function runAuth(ctx, record) {
  await record('auth', '平台超管登录', async () => {
    const data = await login('platformAdmin');
    ctx.adminToken = data.token;
    assert(Array.isArray(data.menus) && data.menus.length >= 16, `menus=${data.menus?.length}`);
    assert(data.permissions?.includes('platform:role:manage'), 'permissions 缺 platform:role:manage');
    assert(data.platformUser?.roleKey === 'SUPER_ADMIN', `roleKey=${data.platformUser?.roleKey}`);
  });

  await record('auth', '商家管理员登录', async () => {
    const data = await loginMerchant('merchantAdmin');
    ctx.merchantAdminToken = data.token;
    assert(data.roleKey === 'MERCHANT_ADMIN', `roleKey=${data.roleKey}`);
    assert(data.permissions?.length === 8, `permissions=${data.permissions?.length}`);
  });

  await record('auth', '商家经理登录', async () => {
    const data = await loginMerchant('merchantManager');
    ctx.merchantManagerToken = data.token;
    assert(data.roleKey === 'MERCHANT_MANAGER', `roleKey=${data.roleKey}`);
    assert(data.permissions?.length === 5, `permissions=${data.permissions?.length}`);
  });

  await record('auth', '商家员工登录', async () => {
    const data = await loginMerchant('merchantStaff');
    ctx.merchantStaffToken = data.token;
    assert(data.roleKey === 'MERCHANT_STAFF', `roleKey=${data.roleKey}`);
    assert(data.permissions?.length === 1 && data.permissions[0] === 'merchant:order:ship',
      `permissions=${data.permissions?.join(',')}`);
  });

  await record('auth', '买家登录', async () => {
    const data = await loginBuyer('buyer');
    ctx.buyerToken = data.token;
    assert(!!data.token, 'token 为空');
  });

  if (config.write) {
    await record('auth', '测试买家登录（写入模式）', async () => {
      const data = await loginBuyer('writeBuyer');
      ctx.writeBuyerToken = data.token;
      assert(!!data.token, 'token 为空');
    });
  }

  await record('auth', '错误密码返回业务码 401', async () => {
    const response = await request('POST', '/api/platform/auth/login', {
      body: { username: 'admin', password: 'wrong-password' },
    });
    expectCode(response, 401, 'wrong password');
  });

  await record('auth', '未登录访问平台接口返回 HTTP 401', async () => {
    const response = await request('GET', '/api/platform/dashboard/overview');
    expectHttp(response, 401, 'no token');
  });
}

export async function runProduct(ctx, record) {
  await record('product', '公开商品列表', async () => {
    const data = expectCode(
      await request('GET', '/api/public/products?pageNum=1&pageSize=5'),
      200,
      'public products',
    );
    assert(Array.isArray(data.list) && data.list.length > 0, '商品列表为空');
  });

  await record('product', '公开商品详情', async () => {
    const data = expectCode(await request('GET', '/api/public/products/1'), 200, 'public product detail');
    assert(data.id === 1, `id=${data.id}`);
  });

  await record('product', '商家商品列表', async () => {
    const data = expectCode(
      await request('GET', '/api/merchant/products?pageNum=1&pageSize=5', { token: ctx.merchantAdminToken }),
      200,
      'merchant products',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
  });

  await record('product', '平台商品审核列表', async () => {
    const data = expectCode(
      await request('GET', '/api/platform/product-audits?pageNum=1&pageSize=5', { token: ctx.adminToken }),
      200,
      'platform product audits',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
  });
}

export async function runTrade(ctx, record) {
  await record('cart-order', '买家购物车', async () => {
    const data = expectCode(await request('GET', '/api/member/cart', { token: ctx.buyerToken }), 200, 'cart');
    assert(Array.isArray(data.stores), 'stores 不是数组');
  });

  await record('cart-order', '买家订单列表', async () => {
    const data = expectCode(
      await request('GET', '/api/member/orders?pageNum=1&pageSize=5', { token: ctx.buyerToken }),
      200,
      'member orders',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
  });

  await record('cart-order', '商家订单列表', async () => {
    const data = expectCode(
      await request('GET', '/api/merchant/orders?pageNum=1&pageSize=5', { token: ctx.merchantAdminToken }),
      200,
      'merchant orders',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
    for (const row of data.list) {
      assert(typeof row.shippingBlocked === 'boolean', `shippingBlocked=${row.shippingBlocked}`);
    }
  });

  await record('cart-order', '平台订单列表', async () => {
    const data = expectCode(
      await request('GET', '/api/platform/orders?pageNum=1&pageSize=5', { token: ctx.adminToken }),
      200,
      'platform orders',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
  });

  await record('aftersale', '买家售后列表', async () => {
    const data = expectCode(
      await request('GET', '/api/member/after-sales?pageNum=1&pageSize=5', { token: ctx.buyerToken }),
      200,
      'member after-sales',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
  });

  await record('aftersale', '商家售后列表', async () => {
    const data = expectCode(
      await request('GET', '/api/merchant/after-sales?pageNum=1&pageSize=5', { token: ctx.merchantAdminToken }),
      200,
      'merchant after-sales',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
    for (const row of data.list) {
      assert(Array.isArray(row.items), `items 不是数组: ${row.afterSaleNo}`);
      assert(typeof row.itemCount === 'number', `itemCount=${row.itemCount}`);
    }
  });

  await record('aftersale', '平台售后列表', async () => {
    const data = expectCode(
      await request('GET', '/api/platform/after-sales?pageNum=1&pageSize=5', { token: ctx.adminToken }),
      200,
      'platform after-sales',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
  });

  if (!config.write) {
    record.skip('payment', 'Mock 支付与退款链路', '需要 --write 或 AOLO_API_WRITE=1');
    return;
  }

  await record('cart-order', '清空测试买家购物车', async () => {
    const cart = expectCode(await request('GET', '/api/member/cart', { token: ctx.writeBuyerToken }), 200, 'write cart');
    for (const store of cart.stores ?? []) {
      for (const item of store.items ?? []) {
        expectCode(await request('DELETE', `/api/member/cart/items/${item.id}`, { token: ctx.writeBuyerToken }),
          200, 'clear cart item');
      }
    }
  });

  await record('cart-order', '加入购物车并勾选', async () => {
    const added = expectCode(
      await request('POST', '/api/member/cart/items', {
        token: ctx.writeBuyerToken,
        body: { skuId: config.trade.skuId, quantity: config.trade.quantity },
      }),
      200,
      'add cart item',
    );
    const itemId = added.cartItemId ?? added.itemId ?? added.id;
    assert(!!itemId, `add cart result=${JSON.stringify(added)}`);
    expectCode(
      await request('PUT', `/api/member/cart/items/${itemId}`, {
        token: ctx.writeBuyerToken,
        body: { quantity: config.trade.quantity, checked: true },
      }),
      200,
      'check cart item',
    );
  });

  await record('cart-order', '提交订单', async () => {
    const addresses = expectCode(
      await request('GET', '/api/member/addresses', { token: ctx.writeBuyerToken }),
      200,
      'write buyer addresses',
    );
    const addressId = addresses.find((item) => item.isDefault)?.id ?? addresses[0]?.id;
    assert(!!addressId, 'write buyer 缺少收货地址');
    const data = expectCode(
      await request('POST', '/api/member/orders', {
        token: ctx.writeBuyerToken,
        body: {
          requestId: `api-${uuid()}`,
          addressId,
          remark: config.trade.remark,
        },
      }),
      200,
      'create order',
    );
    assert(!!data.orderNo, `orderNo=${data.orderNo}`);
    ctx.writeOrderNo = data.orderNo;
  });

  if (!ctx.writeOrderNo) {
    return;
  }

  await record('payment', 'Mock 支付成功', async () => {
    const data = expectCode(
      await request('POST', `/api/member/orders/${ctx.writeOrderNo}/pay`, { token: ctx.writeBuyerToken }),
      200,
      'mock pay',
    );
    assert(!!data.paymentNo && !!data.payTime, `paymentNo/payTime 缺失: ${JSON.stringify(data)}`);
    const detail = expectCode(
      await request('GET', `/api/member/orders/${ctx.writeOrderNo}`, { token: ctx.writeBuyerToken }),
      200,
      'paid order detail',
    );
    assert(detail.status === 'PAID', `order status=${detail.status}`);
    ctx.writeSubOrderNo = detail.subs?.[0]?.subOrderNo;
    ctx.writeOrderItemId = detail.subs?.[0]?.items?.[0]?.id;
    assert(!!ctx.writeSubOrderNo && !!ctx.writeOrderItemId, '缺子订单或订单项');
  });

  if (!ctx.writeSubOrderNo) {
    return;
  }

  await record('aftersale', '申请仅退款', async () => {
    const data = expectCode(
      await request('POST', '/api/member/after-sales', {
        token: ctx.writeBuyerToken,
        body: {
          subOrderNo: ctx.writeSubOrderNo,
          type: 'REFUND_ONLY',
          reason: 'API 自动化回归退款',
          description: '自动化套件 Mock 支付后清理',
          items: [{ orderItemId: ctx.writeOrderItemId, quantity: config.trade.quantity }],
        },
      }),
      200,
      'apply after-sale',
    );
    assert(!!data.afterSaleNo, `afterSaleNo=${data.afterSaleNo}`);
    ctx.writeAfterSaleNo = data.afterSaleNo;
  });

  if (!ctx.writeAfterSaleNo) {
    return;
  }

  await record('aftersale', '售后中订单透出状态并拦截发货', async () => {
    const shipFailure = await request('POST', `/api/merchant/orders/${ctx.writeSubOrderNo}/ship`, {
      token: ctx.merchantAdminToken,
      body: { logisticsCompany: '顺丰', logisticsNo: 'SF0000000000' },
    });
    assert(
      shipFailure.json?.code === 409,
      `ship: HTTP ${shipFailure.status} / ${JSON.stringify(shipFailure.json).slice(0, 200)}`,
    );
    assert(String(shipFailure.json?.msg ?? '').includes('进行中的售后'), `ship msg=${shipFailure.json?.msg}`);

    const orders = expectCode(
      await request('GET', `/api/merchant/orders?keyword=${ctx.writeSubOrderNo}&pageNum=1&pageSize=5`, {
        token: ctx.merchantAdminToken,
      }),
      200,
      'merchant orders with active after-sale',
    );
    const row = orders.list?.find((item) => item.subOrderNo === ctx.writeSubOrderNo);
    assert(!!row, '商家订单列表缺少目标子订单');
    assert(row.shippingBlocked === true, `shippingBlocked=${row.shippingBlocked}`);
    assert(row.afterSaleNo === ctx.writeAfterSaleNo, `afterSaleNo=${row.afterSaleNo}`);
    assert(row.afterSaleStatus === 'PENDING_MERCHANT', `afterSaleStatus=${row.afterSaleStatus}`);

    const detail = expectCode(
      await request('GET', `/api/merchant/orders/${ctx.writeSubOrderNo}`, { token: ctx.merchantAdminToken }),
      200,
      'merchant order detail with active after-sale',
    );
    assert(detail.shippingBlocked === true, `detail shippingBlocked=${detail.shippingBlocked}`);
    assert(detail.afterSaleNo === ctx.writeAfterSaleNo, `detail afterSaleNo=${detail.afterSaleNo}`);

    const sales = expectCode(
      await request('GET', `/api/merchant/after-sales?keyword=${ctx.writeAfterSaleNo}&pageNum=1&pageSize=5`, {
        token: ctx.merchantAdminToken,
      }),
      200,
      'merchant after-sales with items',
    );
    const sale = sales.list?.find((item) => item.afterSaleNo === ctx.writeAfterSaleNo);
    assert(!!sale, '商家售后列表缺少目标售后单');
    assert(Array.isArray(sale.items) && sale.items.length === 1, `items=${JSON.stringify(sale.items)}`);
    assert(!!sale.items[0].productName, '售后商品缺少名称');
    assert(sale.itemCount === config.trade.quantity, `itemCount=${sale.itemCount}`);
  });

  await record('aftersale', '商家同意并退款完成', async () => {
    expectCode(
      await request('POST', `/api/merchant/after-sales/${ctx.writeAfterSaleNo}/approve`, {
        token: ctx.merchantAdminToken,
        body: { remark: 'API 自动化退款' },
      }),
      200,
      'approve after-sale',
    );
    const detail = expectCode(
      await request('GET', `/api/member/after-sales/${ctx.writeAfterSaleNo}`, { token: ctx.writeBuyerToken }),
      200,
      'after-sale detail',
    );
    assert(detail.status === 'COMPLETED', `after-sale status=${detail.status}`);
  });
}

export async function runCoupon(ctx, record) {
  await record('coupon', '买家可领取优惠券', async () => {
    const data = expectCode(
      await request('GET', '/api/member/coupons/available', { token: ctx.buyerToken }),
      200,
      'available coupons',
    );
    assert(Array.isArray(data), 'data 不是数组');
  });

  await record('coupon', '我的优惠券', async () => {
    const data = expectCode(
      await request('GET', '/api/member/coupons', { token: ctx.buyerToken }),
      200,
      'my coupons',
    );
    assert(Array.isArray(data), 'data 不是数组');
  });

  await record('coupon', '平台优惠券列表', async () => {
    const data = expectCode(
      await request('GET', '/api/platform/coupons?pageNum=1&pageSize=5', { token: ctx.adminToken }),
      200,
      'platform coupons',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
  });
}

export async function runSeckill(ctx, record) {
  await record('seckill', '公开秒杀活动', async () => {
    const data = expectCode(
      await request('GET', '/api/public/seckill/activities'),
      200,
      'public seckill activities',
    );
    assert(Array.isArray(data), 'data 不是数组');
  });

  await record('seckill', '平台秒杀活动列表', async () => {
    const data = expectCode(
      await request('GET', '/api/platform/seckill/activities?pageNum=1&pageSize=5', { token: ctx.adminToken }),
      200,
      'platform seckill activities',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
  });
}

export async function runRbac(ctx, record) {
  await record('rbac', '平台角色列表', async () => {
    const data = expectCode(
      await request('GET', '/api/platform/rbac/roles', { token: ctx.adminToken }),
      200,
      'platform roles',
    );
    assert(Array.isArray(data) && data.length >= 3, `roles=${data.length}`);
  });

  await record('rbac', '平台当前菜单', async () => {
    const data = expectCode(
      await request('GET', '/api/platform/rbac/menus/mine', { token: ctx.adminToken }),
      200,
      'platform menus',
    );
    assert(Array.isArray(data) && data.length >= 16, `menus=${data.length}`);
  });

  await record('rbac', '员工访问子账号列表 403', async () => {
    expectHttp(
      await request('GET', '/api/merchant/sub-accounts', { token: ctx.merchantStaffToken }),
      403,
      'staff sub-accounts',
    );
  });

  await record('rbac', '经理访问子账号列表 403', async () => {
    expectHttp(
      await request('GET', '/api/merchant/sub-accounts', { token: ctx.merchantManagerToken }),
      403,
      'manager sub-accounts',
    );
  });

  await record('rbac', '管理员访问子账号列表 200', async () => {
    expectCode(
      await request('GET', '/api/merchant/sub-accounts?pageNum=1&pageSize=5', { token: ctx.merchantAdminToken }),
      200,
      'admin sub-accounts',
    );
  });

  await record('rbac', '经理可写商品（404 证明权限通过）', async () => {
    const response = await request('DELETE', '/api/merchant/products/999999', { token: ctx.merchantManagerToken });
    expectCode(response, 404, 'manager delete product');
  });

  await record('rbac', '员工写商品 403', async () => {
    expectHttp(
      await request('DELETE', '/api/merchant/products/999999', { token: ctx.merchantStaffToken }),
      403,
      'staff delete product',
    );
  });
}

export async function runDashboard(ctx, record) {  await record('dashboard', '平台看板', async () => {
    const data = expectCode(
      await request('GET', '/api/platform/dashboard/overview', { token: ctx.adminToken }),
      200,
      'platform dashboard',
    );
    assert(Number(data.merchantTotal) > 0, `merchantTotal=${data.merchantTotal}`);
    assert(Array.isArray(data.trend) && data.trend.length === 7, `trend=${data.trend?.length}`);
  });

  await record('dashboard', '商家看板', async () => {
    const data = expectCode(
      await request('GET', '/api/merchant/dashboard/overview', { token: ctx.merchantAdminToken }),
      200,
      'merchant dashboard',
    );
    assert(Array.isArray(data.trend) && data.trend.length === 7, `trend=${data.trend?.length}`);
  });

  await record('dashboard', '员工可看商家看板', async () => {
    expectCode(
      await request('GET', '/api/merchant/dashboard/overview', { token: ctx.merchantStaffToken }),
      200,
      'staff dashboard',
    );
  });
}

export async function runObservability(ctx, record) {
  await record('observability', '健康检查 UP', async () => {
    const response = await request('GET', '/api/public/health');
    expectHttp(response, 200, 'health');
    assert(response.json?.status === 'UP', `status=${response.json?.status}`);
    assert(response.json?.checks?.database === 'UP', `database=${response.json?.checks?.database}`);
    assert(response.json?.checks?.redis === 'UP', `redis=${response.json?.checks?.redis}`);
  });

  await record('observability', 'traceId 响应头', async () => {
    const response = await request('GET', '/api/public/categories/tree');
    expectCode(response, 200, 'category tree');
    const traceId = response.headers.get('x-trace-id') ?? '';
    assert(/^[A-Za-z0-9_-]{8,64}$/.test(traceId), `traceId=${traceId}`);
  });

  await record('observability', 'traceId 透传', async () => {
    const traceId = 'api-trace-12345678';
    const response = await request('GET', '/api/public/products/1', {
      headers: { 'X-Trace-Id': traceId },
    });
    expectCode(response, 200, 'product detail');
    assert(response.headers.get('x-trace-id') === traceId,
      `traceId=${response.headers.get('x-trace-id')}`);
  });

  await record('contract', '商家店铺运费字段', async () => {
    const data = expectCode(
      await request('GET', '/api/merchant/store', { token: ctx.merchantAdminToken }),
      200,
      'merchant store',
    );
    assert(data.shippingFee !== undefined && data.freeShippingThreshold !== undefined,
      '店铺缺少运费字段');
    assert(typeof data.shippingFee === 'number', `shippingFee=${data.shippingFee}`);
  });

  await record('contract', '买家订单运费字段', async () => {
    const data = expectCode(
      await request('GET', '/api/member/orders?pageNum=1&pageSize=5', { token: ctx.buyerToken }),
      200,
      'member orders',
    );
    assert(Array.isArray(data.list), 'list 不是数组');
    if (data.list.length > 0) {
      assert(Object.prototype.hasOwnProperty.call(data.list[0], 'shippingFee'),
        '订单缺少 shippingFee');
      assert(typeof data.list[0].shippingFee === 'number',
        `shippingFee=${data.list[0].shippingFee}`);
    }
  });
}
