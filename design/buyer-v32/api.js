/* Aolo 买家端 V3.2 原型 · API stub 层
 * 所有页面只通过这里取数，后续 DSH 接入真实接口时保持函数签名不变即可。
 */
(function () {
  const delay = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

  // TODO: replace with GET /api/public/products?categoryId=&keyword=&sort=&pageNum=&pageSize=
  async function fetchProducts({ category = 'all', q = '', sort = 'default', page = 1, pageSize = 8 } = {}) {
    await delay(360);
    let list = window.DB.products.slice();
    if (category && category !== 'all') list = list.filter((p) => p.category === category);
    if (q) {
      const key = q.trim().toLowerCase();
      list = list.filter((p) => (p.name + p.subtitle + p.store).toLowerCase().includes(key));
    }
    if (sort === 'price-asc') list.sort((a, b) => a.price - b.price);
    if (sort === 'price-desc') list.sort((a, b) => b.price - a.price);
    if (sort === 'sales') list.sort((a, b) => parseFloat(b.sales) - parseFloat(a.sales));
    const total = list.length;
    const start = (page - 1) * pageSize;
    return { list: list.slice(start, start + pageSize), total, page, pageSize };
  }

  // TODO: replace with GET /api/public/products/{id}
  async function fetchProduct(id) {
    await delay(300);
    const product = window.DB.products.find((p) => String(p.id) === String(id));
    return product || window.DB.products[0];
  }

  // TODO: replace with GET /api/public/seckill
  async function fetchSeckill() {
    await delay(320);
    return window.DB.seckill.map((item) => ({
      ...item,
      product: window.DB.products.find((p) => p.id === item.productId),
    }));
  }

  // TODO: replace with GET /api/member/orders
  async function fetchOrders(status = 'all') {
    await delay(380);
    const list = window.DB.orders.filter((o) => status === 'all' || o.statusKey === status);
    return list;
  }

  // TODO: replace with GET /api/member/after-sales
  async function fetchAfterSales(status = 'all') {
    await delay(380);
    return window.DB.afterSales.filter((a) => status === 'all' || a.statusKey === status);
  }

  // TODO: replace with GET /api/member/profile
  async function fetchProfile() {
    await delay(300);
    return window.DB.user;
  }

  window.api = { fetchProducts, fetchProduct, fetchSeckill, fetchOrders, fetchAfterSales, fetchProfile };
})();
