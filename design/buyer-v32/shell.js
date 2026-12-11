/* Aolo 买家端 V3.2 原型 · 共享 App Shell
 * 统一注入图标 sprite、顶部导航、页脚、移动端 Tabbar，并处理购物车抽屉 / 头像菜单 / 搜索。
 * 页面只写 main 内容；禁止复制或改写这里的导航结构。
 */
(function () {
  const ICONS = {
    search: '<circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/>',
    bag: '<path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4Z"/><path d="M3 6h18"/><path d="M16 10a4 4 0 0 1-8 0"/>',
    user: '<path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>',
    menu: '<line x1="4" x2="20" y1="12" y2="12"/><line x1="4" x2="20" y1="6" y2="6"/><line x1="4" x2="20" y1="18" y2="18"/>',
    x: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
    'chevron-down': '<path d="m6 9 6 6 6-6"/>',
    'chevron-right': '<path d="m9 18 6-6-6-6"/>',
    home: '<path d="m3 9 9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><polyline points="9 22 9 12 15 12 15 22"/>',
    grid: '<rect width="7" height="7" x="3" y="3" rx="1"/><rect width="7" height="7" x="14" y="3" rx="1"/><rect width="7" height="7" x="14" y="14" rx="1"/><rect width="7" height="7" x="3" y="14" rx="1"/>',
    zap: '<polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/>',
    'shield-check': '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/>',
    truck: '<path d="M14 18V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v11a1 1 0 0 0 1 1h2"/><path d="M15 18H9"/><path d="M19 18h2a1 1 0 0 0 1-1v-3.65a1 1 0 0 0-.22-.624l-3.48-4.35A1 1 0 0 0 17.52 8H14"/><circle cx="17" cy="18" r="2"/><circle cx="7" cy="18" r="2"/>',
    'refresh-ccw': '<path d="M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16"/><path d="M16 16h5v5"/>',
    star: '<polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/>',
    heart: '<path d="M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z"/>',
    plus: '<path d="M5 12h14"/><path d="M12 5v14"/>',
    minus: '<path d="M5 12h14"/>',
    check: '<path d="M20 6 9 17l-5-5"/>',
    clock: '<circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/>',
    package: '<path d="M11 21.73a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73z"/><path d="M12 22V12"/><path d="m3.3 7 7.7 4.5 7.7-4.5"/><path d="m7.5 4.27 9 5.15"/>',
    'credit-card': '<rect width="20" height="14" x="2" y="5" rx="2"/><line x1="2" x2="22" y1="10" y2="10"/>',
    'map-pin': '<path d="M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 16 0"/><circle cx="12" cy="10" r="3"/>',
    ticket: '<path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/><path d="M13 5v2"/><path d="M13 17v2"/><path d="M13 11v2"/>',
    'message-circle': '<path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z"/>',
    'arrow-right': '<path d="M5 12h14"/><path d="m12 5 7 7-7 7"/>',
    'arrow-left': '<path d="m12 19-7-7 7-7"/><path d="M19 12H5"/>',
    sparkles: '<path d="m12 3-1.9 5.8a2 2 0 0 1-1.3 1.3L3 12l5.8 1.9a2 2 0 0 1 1.3 1.3L12 21l1.9-5.8a2 2 0 0 1 1.3-1.3L21 12l-5.8-1.9a2 2 0 0 1-1.3-1.3Z"/><path d="M5 3v4"/><path d="M19 17v4"/><path d="M3 5h4"/><path d="M17 19h4"/>',
    'badge-check': '<path d="M3.85 8.62a4 4 0 0 1 4.78-4.77 4 4 0 0 1 6.74 0 4 4 0 0 1 4.78 4.78 4 4 0 0 1 0 6.74 4 4 0 0 1-4.77 4.78 4 4 0 0 1-6.75 0 4 4 0 0 1-4.78-4.77 4 4 0 0 1 0-6.76Z"/><path d="m9 12 2 2 4-4"/>',
    store: '<path d="M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8"/><path d="M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    smartphone: '<rect width="14" height="20" x="5" y="2" rx="2" ry="2"/><path d="M12 18h.01"/>',
    laptop: '<path d="M20 16V7a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v9m16 0H4m16 0 1.28 2.55a1 1 0 0 1-.9 1.45H3.62a1 1 0 0 1-.9-1.45L4 16"/>',
    shirt: '<path d="M20.38 3.46 16 2a4 4 0 0 1-8 0L3.62 3.46a2 2 0 0 0-1.34 2.23l.58 3.47a1 1 0 0 0 .99.84H6v10c0 1.1.9 2 2 2h8a2 2 0 0 0 2-2V10h2.15a1 1 0 0 0 .99-.84l.58-3.47a2 2 0 0 0-1.34-2.23z"/>',
    apple: '<path d="M12 20.94c1.5 0 2.75 1.06 4 1.06 3 0 6-8 6-12.22A4.91 4.91 0 0 0 17 5c-2.22 0-4 1.44-5 2-1-.56-2.78-2-5-2a4.9 4.9 0 0 0-5 4.78C2 14 5 22 8 22c1.25 0 2.5-1.06 4-1.06Z"/><path d="M10 2c1 .5 2 2 2 5"/>',
    sofa: '<path d="M20 9V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v3"/><path d="M2 16a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-5a2 2 0 0 0-4 0v2H6v-2a2 2 0 0 0-4 0Z"/><path d="M4 18v2"/><path d="M20 18v2"/>',
    dumbbell: '<path d="m6.5 6.5 11 11"/><path d="m21 21-1-1"/><path d="m3 3 1 1"/><path d="m18 22 4-4"/><path d="m2 6 4-4"/><path d="m3 10 7-7"/><path d="m14 21 7-7"/>',
    baby: '<path d="M9 12h.01"/><path d="M15 12h.01"/><path d="M10 16c.5.3 1.2.5 2 .5s1.5-.2 2-.5"/><path d="M19 6.3a9 9 0 0 1 1.8 3.9 2 2 0 0 1 0 3.6 9 9 0 0 1-17.6 0 2 2 0 0 1 0-3.6A9 9 0 0 1 12 3c2 0 3.5 1.1 3.5 2.5s-.9 2.5-2 2.5c-.8 0-1.5-.4-1.5-1"/>',
    'book-open': '<path d="M12 7v14"/><path d="M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-6a3 3 0 0 0-3 3 3 3 0 0 0-3-3z"/>',
    car: '<path d="M19 17h2c.6 0 1-.4 1-1v-3c0-.9-.7-1.7-1.5-1.9C18.7 10.6 16 10 16 10s-1.3-1.4-2.2-2.3c-.5-.4-1.1-.7-1.8-.7H5c-.6 0-1.1.4-1.4.9l-1.4 2.9A3.7 3.7 0 0 0 2 12v4c0 .6.4 1 1 1h2"/><circle cx="7" cy="17" r="2"/><path d="M9 17h6"/><circle cx="17" cy="17" r="2"/>',
    'paw-print': '<circle cx="11" cy="4" r="2"/><circle cx="18" cy="8" r="2"/><circle cx="20" cy="16" r="2"/><path d="M9 10a5 5 0 0 1 5 5v3.5a3.5 3.5 0 0 1-6.84 1.045Q6.52 17.48 4.46 16.84A3.5 3.5 0 0 1 5.5 10Z"/>',
    gem: '<path d="M6 3h12l4 6-10 13L2 9Z"/><path d="M11 3 8 9l4 13 4-13-3-6"/><path d="M2 9h20"/>',
    settings: '<path d="M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z"/><circle cx="12" cy="12" r="3"/>',
    'log-out': '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" x2="9" y1="12" y2="12"/>',
    eye: '<path d="M2.06 12.35a1 1 0 0 1 0-.7 10.75 10.75 0 0 1 19.88 0 1 1 0 0 1 0 .7 10.75 10.75 0 0 1-19.88 0"/><circle cx="12" cy="12" r="3"/>',
    lock: '<rect width="18" height="11" x="3" y="11" rx="2" ry="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>',
    headphones: '<path d="M3 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a9 9 0 0 1 18 0v7a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3"/>',
    watch: '<circle cx="12" cy="12" r="6"/><path d="M12 10v2l1 1"/><path d="m16.13 7.66-.81-3.23a2 2 0 0 0-1.94-1.51h-2.76a2 2 0 0 0-1.94 1.51l-.81 3.23"/><path d="m7.88 16.36.8 3.17a2 2 0 0 0 1.94 1.51h2.75a2 2 0 0 0 1.94-1.5l.81-3.18"/>',
    coffee: '<path d="M10 2v2"/><path d="M14 2v2"/><path d="M16 8a1 1 0 0 1 1 1v8a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V9a1 1 0 0 1 1-1h14a4 4 0 1 1 0 8h-1"/><path d="M6 2v2"/>',
    trash: '<path d="M3 6h18"/><path d="M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6"/><path d="M8 6V4c0-1 1-2 2-2h4c0 1 2 2 2 2v2"/><line x1="10" x2="10" y1="11" y2="17"/><line x1="14" x2="14" y1="11" y2="17"/>',
    filter: '<polygon points="22 3 2 3 10 12.46 10 19 14 21 14 12.46 22 3"/>',
    'chevrons-up-down': '<path d="m7 15 5 5 5-5"/><path d="m7 9 5-5 5 5"/>',
  };

  const sprite = document.createElement('div');
  sprite.id = 'icon-sprite';
  sprite.setAttribute('aria-hidden', 'true');
  sprite.style.cssText = 'position:absolute;width:0;height:0;overflow:hidden';
  sprite.innerHTML = '<svg xmlns="http://www.w3.org/2000/svg">' +
    Object.keys(ICONS).map((name) => `<symbol id="i-${name}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">${ICONS[name]}</symbol>`).join('') +
    '</svg>';

  function icon(name, cls) {
    return `<svg class="ic ${cls || ''}" aria-hidden="true"><use href="#i-${name}"></use></svg>`;
  }

  function money(value) {
    return '¥' + Number(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }

  const cartState = {
    items: [
      { id: 1, name: '华为 Mate 70 Pro', img: 'assets/products/p001.jpg', spec: '曜石黑 / 12GB+256GB', price: 5069.22, qty: 1 },
      { id: 14, name: '洽洽 小黄袋每日坚果 780g', img: 'assets/products/p148.jpg', spec: '780g / 30 袋', price: 129, qty: 1 },
    ],
  };

  function cartCount() {
    return cartState.items.reduce((sum, item) => sum + item.qty, 0);
  }

  function renderCart() {
    const body = document.getElementById('cart-body');
    const foot = document.getElementById('cart-foot');
    if (!body || !foot) return;
    if (!cartState.items.length) {
      body.innerHTML = `<div class="empty small">${icon('bag')}<b>购物车还是空的</b><p>去首页逛逛，把好物带回家。</p><a class="btn btn-primary btn-sm" href="index.html">去逛逛</a></div>`;
      foot.innerHTML = '';
      return;
    }
    body.innerHTML = cartState.items.map((item) => `
      <div class="cart-line" data-id="${item.id}">
        <img src="${item.img}" alt="${item.name}" />
        <div class="cart-line-main">
          <b>${item.name}</b>
          <span class="sub">${item.spec}</span>
          <div class="cart-line-foot">
            <span class="price sm">${money(item.price)}</span>
            <div class="stepper sm">
              <button type="button" data-cart-minus="${item.id}" aria-label="减少">${icon('minus')}</button>
              <span>${item.qty}</span>
              <button type="button" data-cart-plus="${item.id}" aria-label="增加">${icon('plus')}</button>
            </div>
          </div>
        </div>
      </div>`).join('');
    const subtotal = cartState.items.reduce((sum, item) => sum + item.price * item.qty, 0);
    foot.innerHTML = `
      <div class="cart-total"><span>合计</span><b>${money(subtotal)}</b></div>
      <button class="btn btn-primary btn-block" type="button" data-cart-checkout>去结算 · ${cartCount()} 件</button>
      <p class="cart-note">原型演示：结算页沿用现有结算流程</p>`;
  }

  function updateCartBadge() {
    document.querySelectorAll('[data-cart-badge]').forEach((el) => {
      el.textContent = String(cartCount());
      el.classList.toggle('is-zero', cartCount() === 0);
    });
  }

  function bindCart() {
    document.addEventListener('click', (event) => {
      const plus = event.target.closest('[data-cart-plus]');
      const minus = event.target.closest('[data-cart-minus]');
      if (plus) {
        const item = cartState.items.find((x) => String(x.id) === plus.dataset.cartPlus);
        if (item) item.qty += 1;
        renderCart();
        updateCartBadge();
        return;
      }
      if (minus) {
        const item = cartState.items.find((x) => String(x.id) === minus.dataset.cartMinus);
        if (item) item.qty = Math.max(1, item.qty - 1);
        renderCart();
        updateCartBadge();
        return;
      }
      if (event.target.closest('[data-cart-checkout]')) {
        toast('原型演示：结算页沿用现有结算流程');
      }
    });
  }

  function toast(message) {
    let wrap = document.querySelector('.toast-wrap');
    if (!wrap) {
      wrap = document.createElement('div');
      wrap.className = 'toast-wrap';
      document.body.appendChild(wrap);
    }
    const node = document.createElement('div');
    node.className = 'toast';
    node.textContent = message;
    wrap.appendChild(node);
    requestAnimationFrame(() => node.classList.add('show'));
    setTimeout(() => {
      node.classList.remove('show');
      setTimeout(() => node.remove(), 240);
    }, 2200);
  }

  function headerHtml() {
    return `
      <div class="notice">
        <div class="container notice-inner">
          <div class="notice-values">
            <span>${icon('badge-check')} 平台审核</span>
            <span>${icon('shield-check')} 正品保障</span>
            <span>${icon('truck')} 满 99 包邮</span>
            <span>${icon('refresh-ccw')} 7 天无理由</span>
          </div>
          <a class="notice-link" href="orders.html">我的订单 ${icon('arrow-right')}</a>
        </div>
      </div>
      <header class="site-header">
        <div class="container header-inner">
          <button class="icon-btn only-mobile" type="button" data-open-menu aria-label="打开菜单">${icon('menu')}</button>
          <a class="logo" href="index.html" aria-label="Aolo 商城首页">
            <span class="logo-mark">A</span>
            <span class="logo-word">Aolo<em>商城</em></span>
          </a>
          <div class="cat-menu" data-cat-menu>
            <button class="cat-trigger" type="button" data-cat-trigger aria-haspopup="true" aria-expanded="false">
              ${icon('grid')}<span>全部分类</span>${icon('chevron-down')}
            </button>
            <div class="cat-panel" data-cat-panel>
              <div class="cat-panel-side" data-cat-panel-side></div>
              <div class="cat-panel-main" data-cat-panel-main></div>
            </div>
          </div>
          <nav class="main-nav" aria-label="主导航">
            <a href="index.html" data-nav="home">首页</a>
            <a href="products.html" data-nav="products">全部商品</a>
            <a href="index.html#seckill" data-nav="seckill">限时秒杀</a>
            <a href="orders.html" data-nav="orders">我的订单</a>
            <a href="after-sales.html" data-nav="after-sales">退款售后</a>
          </nav>
          <form class="header-search" role="search" data-search-form>
            ${icon('search')}
            <input type="search" name="q" placeholder="搜索商品、店铺" aria-label="搜索商品、店铺" autocomplete="off" />
          </form>
          <div class="header-actions">
            <button class="icon-btn" type="button" data-open-cart aria-label="购物车">
              ${icon('bag')}<span class="badge" data-cart-badge>2</span>
            </button>
            <div class="user-menu">
              <button class="user-trigger" type="button" data-user-trigger aria-haspopup="menu" aria-expanded="false">
                <span class="avatar">林</span>
                <span class="user-name">林小满</span>
                ${icon('chevron-down')}
              </button>
              <div class="user-dropdown" role="menu" data-user-dropdown>
                <div class="user-dropdown-head">
                  <span class="avatar">林</span>
                  <div><b>林小满</b><span class="sub">Aolo 会员 · 138****0001</span></div>
                </div>
                <a href="profile.html" role="menuitem">${icon('user')} 个人中心</a>
                <a href="orders.html" role="menuitem">${icon('package')} 我的订单</a>
                <a href="after-sales.html" role="menuitem">${icon('refresh-ccw')} 退款 / 售后</a>
                <a href="profile.html#assets" role="menuitem">${icon('ticket')} 优惠券</a>
                <button type="button" role="menuitem" data-logout>${icon('log-out')} 退出登录</button>
              </div>
            </div>
          </div>
        </div>
      </header>
      <div class="drawer-mask" data-drawer-mask></div>
      <aside class="mobile-drawer" data-mobile-drawer aria-label="移动端菜单">
        <div class="drawer-head">
          <a class="logo" href="index.html"><span class="logo-mark">A</span><span class="logo-word">Aolo<em>商城</em></span></a>
          <button class="icon-btn" type="button" data-close-menu aria-label="关闭菜单">${icon('x')}</button>
        </div>
        <div class="drawer-user">
          <span class="avatar lg">林</span>
          <div><b>林小满</b><span class="sub">Aolo 会员</span></div>
        </div>
        <form class="drawer-search" role="search" data-search-form>
          ${icon('search')}
          <input type="search" name="q" placeholder="搜索商品、店铺" aria-label="搜索商品、店铺" autocomplete="off" />
        </form>
        <nav class="drawer-nav">
          <a href="index.html" data-nav="home">${icon('home')} 首页</a>
          <a href="products.html" data-nav="products">${icon('grid')} 全部商品</a>
          <a href="index.html#seckill" data-nav="seckill">${icon('zap')} 限时秒杀</a>
          <a href="orders.html" data-nav="orders">${icon('package')} 我的订单</a>
          <a href="after-sales.html" data-nav="after-sales">${icon('refresh-ccw')} 退款售后</a>
          <a href="profile.html" data-nav="profile">${icon('user')} 个人中心</a>
        </nav>
        <div class="drawer-cats">
          <span class="eyebrow">SHOP BY CATEGORY</span>
          <div class="drawer-cat-grid">
            ${window.DB.categories.filter((c) => c.key !== 'all').map((c) => `<a href="products.html?cat=${c.key}">${icon(c.icon)}<span>${c.name}</span></a>`).join('')}
          </div>
        </div>
      </aside>
      <aside class="cart-drawer" data-cart-drawer aria-label="购物车">
        <div class="drawer-head">
          <div><span class="eyebrow">YOUR BAG</span><h3>购物车</h3></div>
          <button class="icon-btn" type="button" data-close-cart aria-label="关闭购物车">${icon('x')}</button>
        </div>
        <div class="cart-body" id="cart-body"></div>
        <div class="cart-foot" id="cart-foot"></div>
      </aside>`;
  }

  function footerHtml() {
    return `
      <footer class="site-footer">
        <div class="container footer-grid">
          <div class="footer-brand">
            <a class="logo" href="index.html"><span class="logo-mark">A</span><span class="logo-word">Aolo<em>商城</em></span></a>
            <p>12 大品类 · 36 家精选店铺 · 平台逐件审核。<br/>把好物，带回家。</p>
            <div class="footer-tags">
              <span>${icon('badge-check')} 平台审核</span>
              <span>${icon('shield-check')} 正品保障</span>
              <span>${icon('refresh-ccw')} 极速退款</span>
            </div>
          </div>
          <div class="footer-col">
            <b>逛商城</b>
            <a href="index.html">首页</a>
            <a href="products.html">全部商品</a>
            <a href="index.html#seckill">限时秒杀</a>
          </div>
          <div class="footer-col">
            <b>我的</b>
            <a href="orders.html">我的订单</a>
            <a href="after-sales.html">退款 / 售后</a>
            <a href="profile.html">个人中心</a>
          </div>
          <div class="footer-col">
            <b>服务</b>
            <a href="after-sales.html">售后政策</a>
            <a href="profile.html#settings">账户安全</a>
            <a href="index.html">平台保障</a>
          </div>
        </div>
        <div class="container footer-bottom">
          <span>© 2026 Aolo 商城 · 演示原型</span>
          <span>平台审核 · 正品保障 · 7 天无理由</span>
        </div>
      </footer>
      <nav class="mobile-tabbar" aria-label="移动端底部导航">
        <a href="index.html" data-nav="home">${icon('home')}<span>首页</span></a>
        <a href="products.html" data-nav="products">${icon('grid')}<span>全部商品</span></a>
        <a href="orders.html" data-nav="orders">${icon('package')}<span>订单</span></a>
        <a href="profile.html" data-nav="profile">${icon('user')}<span>我的</span></a>
      </nav>`;
  }

  function setActiveNav() {
    const page = document.body.dataset.page || 'home';
    const map = { product: 'products', 'after-sale': 'after-sales' };
    const active = map[page] || page;
    document.querySelectorAll('[data-nav]').forEach((link) => {
      link.classList.toggle('is-active', link.dataset.nav === active);
      if (link.dataset.nav === active) link.setAttribute('aria-current', 'page');
    });
  }

  function bindShell() {
    const drawer = document.querySelector('[data-mobile-drawer]');
    const cart = document.querySelector('[data-cart-drawer]');
    const mask = document.querySelector('[data-drawer-mask]');
    const openPanel = (panel) => {
      panel.classList.add('open');
      mask.classList.add('show');
      document.body.classList.add('no-scroll');
    };
    const closePanels = () => {
      drawer.classList.remove('open');
      cart.classList.remove('open');
      mask.classList.remove('show');
      document.body.classList.remove('no-scroll');
    };
    document.querySelector('[data-open-menu]')?.addEventListener('click', () => openPanel(drawer));
    document.querySelector('[data-close-menu]')?.addEventListener('click', closePanels);
    document.querySelector('[data-open-cart]')?.addEventListener('click', () => { renderCart(); openPanel(cart); });
    document.querySelector('[data-close-cart]')?.addEventListener('click', closePanels);
    mask?.addEventListener('click', closePanels);
    document.addEventListener('keydown', (event) => { if (event.key === 'Escape') closePanels(); });

    const catMenu = document.querySelector('[data-cat-menu]');
    if (catMenu) {
      const catTrigger = catMenu.querySelector('[data-cat-trigger]');
      const panelSide = catMenu.querySelector('[data-cat-panel-side]');
      const panelMain = catMenu.querySelector('[data-cat-panel-main]');
      const tree = window.DB.categoryTree;
      panelSide.innerHTML = tree.map((cat, index) => `
        <button type="button" class="cat-panel-item ${index === 0 ? 'is-active' : ''}" data-panel-cat="${cat.key}">
          ${icon(cat.icon)}<span>${cat.name}</span><em>${cat.count}</em>${icon('chevron-right')}
        </button>`).join('');
      const renderPanel = (key) => {
        const cat = tree.find((x) => x.key === key) || tree[0];
        panelMain.innerHTML = `
          <div class="cat-panel-head">
            <div>
              <span class="eyebrow">${cat.name}</span>
              <h4>${cat.groups.map((g) => g.name).join(' · ')}</h4>
            </div>
            <a class="text-link" href="products.html?cat=${cat.key}">查看全部 ${icon('arrow-right')}</a>
          </div>
          <div class="cat-panel-groups">
            ${cat.groups.map((group) => `
              <div class="cat-panel-group">
                <b>${group.name}</b>
                <div class="cat-links">
                  ${group.items.map((item) => `<a href="products.html?cat=${cat.key}">${item}</a>`).join('')}
                </div>
              </div>`).join('')}
          </div>`;
        panelSide.querySelectorAll('[data-panel-cat]').forEach((btn) => {
          btn.classList.toggle('is-active', btn.dataset.panelCat === cat.key);
        });
      };
      renderPanel(tree[0].key);
      panelSide.addEventListener('mouseover', (event) => {
        const btn = event.target.closest('[data-panel-cat]');
        if (btn && !btn.classList.contains('is-active')) renderPanel(btn.dataset.panelCat);
      });
      panelSide.addEventListener('click', (event) => {
        const btn = event.target.closest('[data-panel-cat]');
        if (btn) renderPanel(btn.dataset.panelCat);
      });
      catTrigger.addEventListener('click', (event) => {
        event.stopPropagation();
        const open = catMenu.classList.toggle('open');
        catTrigger.setAttribute('aria-expanded', String(open));
      });
      document.addEventListener('click', (event) => {
        if (!event.target.closest('[data-cat-menu]')) {
          catMenu.classList.remove('open');
          catTrigger.setAttribute('aria-expanded', 'false');
        }
      });
      document.addEventListener('keydown', (event) => {
        if (event.key === 'Escape') {
          catMenu.classList.remove('open');
          catTrigger.setAttribute('aria-expanded', 'false');
        }
      });
    }

    const trigger = document.querySelector('[data-user-trigger]');
    const dropdown = document.querySelector('[data-user-dropdown]');
    trigger?.addEventListener('click', (event) => {
      event.stopPropagation();
      const open = dropdown.classList.toggle('open');
      trigger.setAttribute('aria-expanded', String(open));
    });
    document.addEventListener('click', (event) => {
      if (!dropdown?.classList.contains('open')) return;
      if (!event.target.closest('.user-menu')) {
        dropdown.classList.remove('open');
        trigger.setAttribute('aria-expanded', 'false');
      }
    });
    document.querySelector('[data-logout]')?.addEventListener('click', () => {
      dropdown.classList.remove('open');
      toast('原型演示：退出登录');
    });

    document.querySelectorAll('[data-search-form]').forEach((form) => {
      form.addEventListener('submit', (event) => {
        event.preventDefault();
        const q = event.currentTarget.querySelector('input').value.trim();
        location.href = 'products.html' + (q ? `?q=${encodeURIComponent(q)}` : '');
      });
    });

    const header = document.querySelector('.site-header');
    const onScroll = () => header?.classList.toggle('is-scrolled', window.scrollY > 8);
    window.addEventListener('scroll', onScroll, { passive: true });
    onScroll();

    updateCartBadge();
    bindCart();
    setActiveNav();
  }

  window.ui = { icon, money, toast };
  window.cart = {
    add(item) {
      const found = cartState.items.find((x) => x.id === item.id);
      if (found) {
        found.qty += item.qty || 1;
      } else {
        cartState.items.push({ ...item, qty: item.qty || 1 });
      }
      renderCart();
      updateCartBadge();
      toast('已加入购物车');
    },
  };

  document.addEventListener('DOMContentLoaded', () => {
    document.body.insertBefore(sprite, document.body.firstChild);
    document.body.insertAdjacentHTML('afterbegin', headerHtml());
    document.body.insertAdjacentHTML('beforeend', footerHtml());
    bindShell();
  });
})();
