/* Aolo 买家端 V3.2 原型 · 页面逻辑（按 body[data-page] 分发） */
(function () {
  const { icon, money, toast } = window.ui;
  const qs = (s, root) => (root || document).querySelector(s);
  const qsa = (s, root) => Array.from((root || document).querySelectorAll(s));

  function productCard(product, index) {
    const tags = (product.tags || []).slice(0, 2).map((tag) => `<span class="tag">${tag}</span>`).join('');
    return `
      <article class="product-card reveal" style="--d:${(index || 0) * 60}ms">
        <a class="product-media" href="product.html?id=${product.id}" aria-label="${product.name}">
          <img src="${product.img}" alt="${product.name}" loading="lazy" />
          <span class="product-tags">${tags}</span>
        </a>
        <div class="product-body">
          <span class="product-store">${product.store}</span>
          <a class="product-name" href="product.html?id=${product.id}">${product.name}</a>
          <p class="product-sub">${product.subtitle}</p>
          <div class="product-foot">
            <div class="product-price">
              <b>${money(product.price)}</b>
              ${product.originalPrice ? `<s>${money(product.originalPrice)}</s>` : ''}
              <span class="sales">已售 ${product.sales}</span>
            </div>
            <button class="add-cart" type="button" data-add-cart="${product.id}" aria-label="加入购物车">${icon('plus')}</button>
          </div>
        </div>
      </article>`;
  }

  function bindAddCart() {
    document.addEventListener('click', (event) => {
      const btn = event.target.closest('[data-add-cart]');
      if (!btn) return;
      event.preventDefault();
      const product = window.DB.products.find((p) => String(p.id) === btn.dataset.addCart);
      if (!product) return;
      window.cart.add({ id: product.id, name: product.name, img: product.img, spec: Object.values(product.specs)[0][0], price: product.price });
      btn.classList.add('added');
      setTimeout(() => btn.classList.remove('added'), 700);
    });
  }

  function renderSkeletons(target, count) {
    target.innerHTML = Array.from({ length: count }).map(() => `
      <div class="product-card skeleton-card" aria-hidden="true">
        <div class="sk-media"></div>
        <div class="product-body">
          <div class="sk-line w40"></div>
          <div class="sk-line w80"></div>
          <div class="sk-line w60"></div>
          <div class="sk-line w30"></div>
        </div>
      </div>`).join('');
  }

  function revealOnScroll() {
    const nodes = qsa('.reveal:not(.in)');
    if (!('IntersectionObserver' in window)) {
      nodes.forEach((n) => n.classList.add('in'));
      return;
    }
    const observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add('in');
          observer.unobserve(entry.target);
        }
      });
    }, { threshold: 0.08 });
    nodes.forEach((n) => observer.observe(n));
  }

  /* ---------------- 首页 ---------------- */
  async function initHome() {
    const heroCats = qs('[data-hero-cats]');
    if (heroCats) {
      const list = qs('[data-hero-cat-list]');
      const flyout = qs('[data-hero-cat-flyout]');
      const tree = window.DB.categoryTree;
      list.innerHTML = tree.map((cat, index) => `
        <a class="hero-cat ${index === 0 ? 'is-active' : ''}" href="products.html?cat=${cat.key}" data-hero-cat="${cat.key}">
          ${icon(cat.icon)}<span>${cat.name}</span>${icon('chevron-right')}
        </a>`).join('');
      const renderFlyout = (key) => {
        const cat = tree.find((x) => x.key === key) || tree[0];
        flyout.innerHTML = `
          <div class="flyout-head">
            <div>
              <span class="eyebrow">${cat.name}</span>
              <b>${cat.groups.map((g) => g.name).join(' · ')}</b>
            </div>
            <a class="text-link" href="products.html?cat=${cat.key}">查看全部 ${icon('arrow-right')}</a>
          </div>
          <div class="flyout-groups">
            ${cat.groups.map((group) => `
              <div class="flyout-group">
                <b>${group.name}</b>
                <div class="cat-links">${group.items.map((item) => `<a href="products.html?cat=${cat.key}">${item}</a>`).join('')}</div>
              </div>`).join('')}
          </div>`;
        list.querySelectorAll('[data-hero-cat]').forEach((link) => {
          link.classList.toggle('is-active', link.dataset.heroCat === cat.key);
        });
      };
      renderFlyout(tree[0].key);
      list.addEventListener('mouseover', (event) => {
        const link = event.target.closest('[data-hero-cat]');
        if (link && !link.classList.contains('is-active')) renderFlyout(link.dataset.heroCat);
      });
      list.addEventListener('focusin', (event) => {
        const link = event.target.closest('[data-hero-cat]');
        if (link) renderFlyout(link.dataset.heroCat);
      });
    }

    const seckillWrap = qs('[data-seckill-list]');
    if (seckillWrap) {
      const items = await window.api.fetchSeckill();
      seckillWrap.innerHTML = items.map((item, index) => {
        const p = item.product;
        const percent = Math.round((item.left / item.total) * 100);
        return `
          <article class="seckill-card reveal" style="--d:${index * 70}ms">
            <a class="seckill-media" href="product.html?id=${p.id}"><img src="${p.img}" alt="${p.name}" loading="lazy" /></a>
            <div class="seckill-body">
              <a class="product-name" href="product.html?id=${p.id}">${p.name}</a>
              <div class="seckill-price"><b>${money(item.price)}</b><s>${money(item.original)}</s></div>
              <div class="progress"><span style="width:${percent}%"></span></div>
              <div class="seckill-meta"><span>剩余 ${item.left} 件</span><span>每人限购 2 件</span></div>
              <a class="btn btn-primary btn-sm btn-block" href="product.html?id=${p.id}">立即抢购</a>
            </div>
          </article>`;
      }).join('');
      startCountdown();
    }

    const grid = qs('[data-recommend-grid]');
    const chips = qs('[data-recommend-chips]');
    if (grid) {
      renderSkeletons(grid, 8);
      const { list } = await window.api.fetchProducts({ pageSize: 100 });
      const all = list;
      const render = (key) => {
        const filtered = key === 'all' ? all : all.filter((p) => p.category === key);
        grid.innerHTML = filtered.slice(0, 8).map((p, i) => productCard(p, i)).join('');
        if (!filtered.length) grid.innerHTML = emptyState('这个分类还没有上架商品', '换个分类逛逛，或看看全部好物。', 'products.html', '查看全部商品');
        revealOnScroll();
      };
      render('all');
      if (chips) {
        const keys = ['all', 'digital', 'appliance', 'home', 'beauty', 'food', 'sports', 'pets', 'jewelry'];
        chips.innerHTML = keys.map((key, index) => {
          const cat = window.DB.categories.find((c) => c.key === key);
          return `<button type="button" class="chip ${index === 0 ? 'is-active' : ''}" data-recommend="${key}">${cat ? cat.name : key}</button>`;
        }).join('');
        chips.addEventListener('click', (event) => {
          const btn = event.target.closest('[data-recommend]');
          if (!btn) return;
          qsa('.chip', chips).forEach((c) => c.classList.remove('is-active'));
          btn.classList.add('is-active');
          render(btn.dataset.recommend);
        });
      }
    }

    const stores = qs('[data-store-list]');
    if (stores) {
      stores.innerHTML = window.DB.stores.map((store, index) => `
        <article class="store-card reveal" style="--d:${index * 60}ms">
          <div class="store-covers">
            <img src="${store.images[0]}" alt="${store.name}" /><img src="${store.images[1]}" alt="${store.name}" />
          </div>
          <div class="store-body">
            <span class="eyebrow">CURATED STORE</span>
            <h3>${store.name}</h3>
            <p class="sub">${store.category} · ${store.count} 件在售</p>
            <div class="store-meta"><span class="rating">${icon('star')} ${store.rating}</span><span>${store.desc}</span></div>
            <a class="text-link" href="products.html">进店逛逛 ${icon('arrow-right')}</a>
          </div>
        </article>`).join('');
    }

    revealOnScroll();
  }

  function startCountdown() {
    const target = Date.now() + (6 * 3600 + 18 * 60 + 56) * 1000;
    const nodes = qsa('[data-countdown]');
    if (!nodes.length) return;
    const tick = () => {
      const left = Math.max(0, target - Date.now());
      const h = String(Math.floor(left / 3600000)).padStart(2, '0');
      const m = String(Math.floor((left % 3600000) / 60000)).padStart(2, '0');
      const s = String(Math.floor((left % 60000) / 1000)).padStart(2, '0');
      nodes.forEach((n) => { n.textContent = `${h}:${m}:${s}`; });
    };
    tick();
    setInterval(tick, 1000);
  }

  function emptyState(title, desc, href, action) {
    return `<div class="empty">${icon('package')}<b>${title}</b><p>${desc}</p>${href ? `<a class="btn btn-primary btn-sm" href="${href}">${action}</a>` : ''}</div>`;
  }

  /* ---------------- 全部商品 ---------------- */
  async function initProducts() {
    const params = new URLSearchParams(location.search);
    const state = {
      category: params.get('cat') || 'all',
      q: params.get('q') || '',
      sort: 'default',
      page: 1,
      pageSize: 9,
      min: null,
      max: null,
      freeOnly: false,
      stockOnly: false,
    };
    const filterCats = qs('[data-filter-cats]');
    const chips = qs('[data-category-chips]');
    const grid = qs('[data-product-grid]');
    const count = qs('[data-result-count]');
    const title = qs('[data-result-title]');
    const searchNote = qs('[data-search-note]');
    const pager = qs('[data-pager]');
    const filterCard = qs('[data-filter-card]');

    const renderCategoryLists = () => {
      const tree = window.DB.categoryTree;
      filterCats.innerHTML = `
        <button type="button" class="filter-cat ${state.category === 'all' ? 'is-active' : ''}" data-cat="all">
          ${icon('grid')}<span>全部商品</span><em>${window.DB.products.length}</em>
        </button>
        ${tree.map((cat) => `
          <button type="button" class="filter-cat ${state.category === cat.key ? 'is-active' : ''}" data-cat="${cat.key}">
            ${icon(cat.icon)}<span>${cat.name}</span><em>${cat.count}</em>
          </button>`).join('')}`;
      chips.innerHTML = window.DB.categories.map((c) => `<button type="button" class="chip ${state.category === c.key ? 'is-active' : ''}" data-cat="${c.key}">${c.name}</button>`).join('');
    };
    renderCategoryLists();

    if (searchNote && state.q) {
      searchNote.innerHTML = `搜索 “${state.q}” 的结果 <button type="button" class="text-link" data-clear-search>清除</button>`;
      searchNote.hidden = false;
    }

    let cache = [];
    async function load() {
      renderSkeletons(grid, 9);
      const res = await window.api.fetchProducts({ category: state.category, q: state.q, sort: state.sort, page: 1, pageSize: 100 });
      cache = res.list.filter((product) => {
        if (state.min != null && product.price < state.min) return false;
        if (state.max != null && product.price > state.max) return false;
        if (state.freeOnly && !(product.tags || []).includes('满99包邮')) return false;
        if (state.stockOnly && product.stock <= 0) return false;
        return true;
      });
      state.page = 1;
      render();
    }

    function render() {
      const total = cache.length;
      const pages = Math.max(1, Math.ceil(total / state.pageSize));
      if (state.page > pages) state.page = pages;
      const start = (state.page - 1) * state.pageSize;
      const list = cache.slice(start, start + state.pageSize);
      count.textContent = `${total} 件商品`;
      const cat = window.DB.categoryTree.find((c) => c.key === state.category);
      title.textContent = state.q ? '搜索结果' : (cat ? cat.name : '全部商品');
      if (!list.length) {
        grid.innerHTML = emptyState('没有找到符合条件的商品', '试试调整分类、价格区间或取消部分筛选。', 'products.html', '重置筛选');
      } else {
        grid.innerHTML = list.map((p, i) => productCard(p, i)).join('');
      }
      pager.innerHTML = pages <= 1 ? '' : `
        <button type="button" class="page-btn" data-page="${state.page - 1}" ${state.page === 1 ? 'disabled' : ''}>上一页</button>
        ${Array.from({ length: pages }).map((_, i) => `<button type="button" class="page-btn ${i + 1 === state.page ? 'is-active' : ''}" data-page="${i + 1}">${i + 1}</button>`).join('')}
        <button type="button" class="page-btn" data-page="${state.page + 1}" ${state.page === pages ? 'disabled' : ''}>下一页</button>`;
      revealOnScroll();
    }

    document.addEventListener('click', (event) => {
      const catBtn = event.target.closest('[data-cat]');
      if (catBtn) {
        state.category = catBtn.dataset.cat;
        renderCategoryLists();
        load();
        return;
      }
      if (event.target.closest('[data-clear-search]')) {
        state.q = '';
        if (searchNote) searchNote.hidden = true;
        history.replaceState(null, '', 'products.html');
        load();
        return;
      }
      if (event.target.closest('[data-toggle-filter]')) {
        filterCard.classList.toggle('open');
      }
    });

    qsa('[data-sort]').forEach((btn) => {
      btn.addEventListener('click', () => {
        qsa('[data-sort]').forEach((b) => b.classList.remove('is-active'));
        btn.classList.add('is-active');
        state.sort = btn.dataset.sort;
        load();
      });
    });

    qs('[data-price-apply]')?.addEventListener('click', () => {
      const min = qs('[data-price-min]').value;
      const max = qs('[data-price-max]').value;
      state.min = min === '' ? null : Number(min);
      state.max = max === '' ? null : Number(max);
      load();
    });

    qs('[data-filter-free]')?.addEventListener('change', (event) => {
      state.freeOnly = event.target.checked;
      load();
    });
    qs('[data-filter-stock]')?.addEventListener('change', (event) => {
      state.stockOnly = event.target.checked;
      load();
    });

    pager.addEventListener('click', (event) => {
      const btn = event.target.closest('[data-page]');
      if (!btn || btn.disabled) return;
      state.page = Number(btn.dataset.page);
      render();
      window.scrollTo({ top: qs('.products-layout').offsetTop - 90, behavior: 'smooth' });
    });

    await load();
  }

  /* ---------------- 商品详情 ---------------- */
  async function initProduct() {
    const params = new URLSearchParams(location.search);
    const product = await window.api.fetchProduct(params.get('id') || 1);
    const category = window.DB.categories.find((c) => c.key === product.category);
    const related = window.DB.products.filter((p) => p.category === product.category && p.id !== product.id).slice(0, 2);
    const gallery = [product.img, ...related.map((p) => p.img)];
    while (gallery.length < 3) gallery.push(product.img);
    const state = { qty: 1, favorite: false, spec: {}, galleryIndex: 0 };
    const addToCart = () => window.cart.add({
      id: product.id,
      name: product.name,
      img: product.img,
      spec: Object.values(state.spec).join(' / '),
      price: product.price,
      qty: state.qty,
    });

    qs('[data-breadcrumb]').innerHTML = `
      <a href="index.html">首页</a> ${icon('chevron-right')}
      <a href="products.html?cat=${product.category}">${category ? category.name : '全部商品'}</a> ${icon('chevron-right')}
      <span>${product.name}</span>`;

    qs('[data-product-main]').src = gallery[0];
    qs('[data-product-main]').alt = product.name;
    qs('[data-product-thumbs]').innerHTML = gallery.map((src, i) => `
      <button type="button" class="thumb ${i === 0 ? 'is-active' : ''}" data-thumb="${i}" aria-label="查看第 ${i + 1} 张图"><img src="${src}" alt="" /></button>`).join('');

    qs('[data-product-info]').innerHTML = `
      <div class="detail-head">
        <div class="detail-tags">${product.tags.map((t) => `<span class="tag">${t}</span>`).join('')}</div>
        <h1>${product.name}</h1>
        <p class="detail-sub">${product.subtitle}</p>
      </div>
      <div class="price-panel">
        <div class="price-main"><span class="yen">¥</span><b>${product.price.toLocaleString('zh-CN', { minimumFractionDigits: 2 })}</b><s>${money(product.originalPrice)}</s><span class="sales">已售 ${product.sales}</span></div>
        <div class="price-meta"><span>库存 ${product.stock} 件</span><span>48 小时内发货</span><span>平台审核</span></div>
      </div>
      <div class="coupon-card">
        <span class="coupon-icon">${icon('ticket')}</span>
        <div><b>满 300 减 30</b><span class="sub">可叠加平台券 · 本店商品可用</span></div>
        <button type="button" class="btn btn-secondary btn-sm" data-claim>领取</button>
      </div>
      <div class="service-row">
        <span>${icon('shield-check')} 正品保障</span>
        <span>${icon('refresh-ccw')} 7 天无理由</span>
        <span>${icon('zap')} 极速退款</span>
        <span>${icon('truck')} 满 99 包邮</span>
      </div>
      <div class="spec-groups">
        ${Object.keys(product.specs).map((group) => `
          <div class="spec-group" data-group="${group}">
            <span class="spec-label">${group}</span>
            <div class="spec-options">
              ${product.specs[group].map((opt, i) => `<button type="button" class="spec ${i === 0 ? 'is-active' : ''}" data-spec="${opt}">${opt}</button>`).join('')}
            </div>
          </div>`).join('')}
      </div>
      <div class="qty-row">
        <span class="spec-label">数量</span>
        <div class="stepper">
          <button type="button" data-qty-minus aria-label="减少数量">${icon('minus')}</button>
          <span data-qty>1</span>
          <button type="button" data-qty-plus aria-label="增加数量">${icon('plus')}</button>
        </div>
        <span class="sub">库存 ${product.stock} 件</span>
      </div>
      <div class="buy-row">
        <button class="btn btn-primary btn-lg" type="button" data-add-detail>加入购物车</button>
        <button class="btn btn-dark btn-lg" type="button" data-buy-now>立即购买</button>
        <button class="icon-btn favorite ${state.favorite ? 'is-active' : ''}" type="button" data-favorite aria-label="收藏">${icon('heart')}</button>
      </div>
      <a class="store-strip" href="products.html">
        <span class="store-avatar">${icon('store')}</span>
        <div><b>${product.store}</b><span class="sub">平台审核 · 48 小时发货 · 7 天无理由</span></div>
        <span class="text-link">进店逛逛 ${icon('arrow-right')}</span>
      </a>`;

    Object.keys(product.specs).forEach((group) => { state.spec[group] = product.specs[group][0]; });

    qs('[data-product-thumbs]').addEventListener('click', (event) => {
      const btn = event.target.closest('[data-thumb]');
      if (!btn) return;
      state.galleryIndex = Number(btn.dataset.thumb);
      qsa('.thumb').forEach((t) => t.classList.toggle('is-active', t === btn));
      qs('[data-product-main]').src = gallery[state.galleryIndex];
    });

    qs('[data-product-info]').addEventListener('click', (event) => {
      const spec = event.target.closest('[data-spec]');
      if (spec) {
        const group = spec.closest('[data-group]');
        qsa('.spec', group).forEach((s) => s.classList.remove('is-active'));
        spec.classList.add('is-active');
        state.spec[group.dataset.group] = spec.dataset.spec;
        return;
      }
      if (event.target.closest('[data-qty-plus]')) { state.qty += 1; qs('[data-qty]').textContent = state.qty; return; }
      if (event.target.closest('[data-qty-minus]')) { state.qty = Math.max(1, state.qty - 1); qs('[data-qty]').textContent = state.qty; return; }
      if (event.target.closest('[data-favorite]')) {
        state.favorite = !state.favorite;
        qs('[data-favorite]').classList.toggle('is-active', state.favorite);
        toast(state.favorite ? '已收藏' : '已取消收藏');
        return;
      }
      if (event.target.closest('[data-claim]')) { toast('原型演示：优惠券已领取'); return; }
      if (event.target.closest('[data-add-detail]')) {
        addToCart();
        return;
      }
      if (event.target.closest('[data-buy-now]')) { location.href = 'orders.html'; }
    });

    qs('[data-mobile-add]')?.addEventListener('click', addToCart);
    qs('[data-mobile-buy]')?.addEventListener('click', () => { location.href = 'orders.html'; });
    const detailImage = qs('[data-detail-image]');
    if (detailImage) detailImage.src = product.img;

    qs('[data-related]').innerHTML = window.DB.products
      .filter((p) => p.id !== product.id)
      .slice(0, 4)
      .map((p, i) => productCard(p, i)).join('');

    qs('[data-review-list]').innerHTML = window.DB.reviews.map((r) => `
      <div class="review-item">
        <div class="review-head"><span class="avatar sm">${r.user.slice(0, 1)}</span><b>${r.user}</b><span class="stars">${'★'.repeat(r.rating)}${'☆'.repeat(5 - r.rating)}</span><span class="sub">${r.date} · ${r.spec}</span></div>
        <p>${r.text}</p>
      </div>`).join('');

    qsa('[data-detail-tab]').forEach((btn) => {
      btn.addEventListener('click', () => {
        qsa('[data-detail-tab]').forEach((b) => b.classList.toggle('is-active', b === btn));
        qsa('[data-detail-panel]').forEach((p) => { p.hidden = p.dataset.detailPanel !== btn.dataset.detailTab; });
      });
    });

    revealOnScroll();
  }

  /* ---------------- 我的订单 ---------------- */
  async function initOrders() {
    const params = new URLSearchParams(location.search);
    const state = { status: params.get('tab') || 'all' };
    const tabs = qs('[data-order-tabs]');
    const list = qs('[data-order-list]');
    const tabDefs = [
      ['all', '全部'], ['unpaid', '待付款'], ['toship', '待发货'], ['toshipReceive', '待收货'], ['done', '已完成'],
    ];
    tabs.innerHTML = tabDefs.map(([key, label]) => `<button type="button" class="chip ${state.status === key ? 'is-active' : ''}" data-status="${key}">${label}</button>`).join('');

    async function render() {
      list.innerHTML = `<div class="order-card skeleton-card"><div class="sk-line w40"></div><div class="sk-line w80"></div><div class="sk-line w60"></div></div>`;
      const orders = state.status === 'all' ? await window.api.fetchOrders('all') : (state.status === 'done' ? await window.api.fetchOrders('done') : await window.api.fetchOrders(state.status));
      if (!orders.length) {
        list.innerHTML = emptyState('这里还没有订单', '换个状态看看，或者去挑几件好物。', 'products.html', '去逛逛');
        return;
      }
      list.innerHTML = orders.map((order) => `
        <article class="order-card reveal">
          <header class="order-head">
            <div class="order-no"><span class="mono">${order.no}</span><span class="sub">${order.time}</span></div>
            <span class="pill ${order.statusKey}">${order.status}</span>
          </header>
          <div class="order-store">${icon('store')} ${order.store}</div>
          <div class="order-items">
            ${order.items.map((item) => `
              <div class="order-item">
                <img src="${item.img}" alt="${item.name}" />
                <div class="order-item-main"><b>${item.name}</b><span class="sub">${item.spec} × ${item.qty}</span></div>
                <span class="price sm">${money(item.price)}</span>
              </div>`).join('')}
          </div>
          <footer class="order-foot">
            <div class="order-sum">
              ${order.discount ? `<span class="sub">已优惠 ${money(order.discount)}</span>` : ''}
              <span>实付 <b class="price">${money(order.total)}</b></span>
            </div>
            <div class="order-actions">
              ${order.actions.map((action, i) => `<button type="button" class="btn ${i === order.actions.length - 1 ? 'btn-dark' : 'btn-secondary'} btn-sm" data-order-action="${action}">${action}</button>`).join('')}
            </div>
          </footer>
        </article>`).join('');
      revealOnScroll();
    }

    tabs.addEventListener('click', (event) => {
      const btn = event.target.closest('[data-status]');
      if (!btn) return;
      qsa('.chip', tabs).forEach((c) => c.classList.remove('is-active'));
      btn.classList.add('is-active');
      state.status = btn.dataset.status;
      history.replaceState(null, '', btn.dataset.status === 'all' ? 'orders.html' : `orders.html?tab=${btn.dataset.status}`);
      render();
    });
    list.addEventListener('click', (event) => {
      const btn = event.target.closest('[data-order-action]');
      if (btn) toast(`原型演示：${btn.dataset.orderAction}`);
    });
    await render();
  }

  /* ---------------- 退款售后 ---------------- */
  async function initAfterSales() {
    const state = { status: 'all' };
    const tabs = qs('[data-as-tabs]');
    const list = qs('[data-as-list]');
    const defs = [['all', '全部'], ['pending', '待商家处理'], ['refunding', '退款中'], ['done', '已完成']];
    tabs.innerHTML = defs.map(([key, label]) => `<button type="button" class="chip ${key === 'all' ? 'is-active' : ''}" data-status="${key}">${label}</button>`).join('');

    async function render() {
      const rows = await window.api.fetchAfterSales(state.status);
      if (!rows.length) {
        list.innerHTML = emptyState('暂无售后记录', '有售后需求时，可以在订单详情里发起申请。', 'orders.html', '查看我的订单');
        return;
      }
      list.innerHTML = rows.map((row) => `
        <article class="as-card reveal">
          <header class="as-head">
            <div class="as-no"><span class="tag">${row.type}</span><span class="mono">${row.no}</span><span class="sub">${row.time}</span></div>
            <span class="pill ${row.statusKey}">${row.status}</span>
          </header>
          <div class="as-store">${icon('store')} ${row.store}</div>
          <div class="as-product">
            <img src="${row.items[0].img}" alt="${row.items[0].name}" />
            <div class="as-product-main">
              <b>${row.items[0].name}</b>
              <span class="sub">${row.items[0].spec} × ${row.items[0].qty}</span>
              ${row.items.length > 1 ? `<span class="sub">共 ${row.items.length} 件商品</span>` : ''}
            </div>
          </div>
          <div class="as-meta">
            <span>售后原因：${row.reason}</span>
            <span>退款金额 <b class="price sm">${money(row.refund)}</b></span>
          </div>
          <footer class="as-foot">
            <span class="sub">申请后商家需在 48 小时内处理</span>
            <div class="order-actions">${row.actions.map((a, i) => `<button type="button" class="btn ${i === 0 ? 'btn-secondary' : 'btn-dark'} btn-sm" data-as-action="${a}">${a}</button>`).join('')}</div>
          </footer>
        </article>`).join('');
      revealOnScroll();
    }
    tabs.addEventListener('click', (event) => {
      const btn = event.target.closest('[data-status]');
      if (!btn) return;
      qsa('.chip', tabs).forEach((c) => c.classList.remove('is-active'));
      btn.classList.add('is-active');
      state.status = btn.dataset.status;
      render();
    });
    list.addEventListener('click', (event) => {
      const btn = event.target.closest('[data-as-action]');
      if (btn) toast(`原型演示：${btn.dataset.asAction}`);
    });
    await render();
  }

  /* ---------------- 个人中心 ---------------- */
  async function initProfile() {
    const user = await window.api.fetchProfile();
    qs('[data-profile-hero]').innerHTML = `
      <div class="profile-identity">
        <span class="avatar xl">林</span>
        <div class="profile-name"><span class="eyebrow">AOLO MEMBER</span><h1>${user.name}</h1><p class="sub">${user.account} · ${user.phone} · ${user.level}</p></div>
      </div>
      <div class="profile-stats">
        <a href="profile.html#assets"><b>${user.couponCount}</b><span>优惠券</span></a>
        <a href="profile.html#assets"><b>${user.favoriteCount}</b><span>收藏</span></a>
        <a href="profile.html#assets"><b>${user.footprintCount}</b><span>足迹</span></a>
        <a href="profile.html#assets"><b>${user.reviewCount}</b><span>评价</span></a>
      </div>`;

    qs('[data-order-quad]').innerHTML = `
      <a href="orders.html?tab=unpaid"><span class="quad-icon">${icon('credit-card')}</span><b>待付款</b><em>${user.orderCounts.unpaid}</em></a>
      <a href="orders.html?tab=toship"><span class="quad-icon">${icon('package')}</span><b>待发货</b><em>${user.orderCounts.toship}</em></a>
      <a href="orders.html?tab=toshipReceive"><span class="quad-icon">${icon('truck')}</span><b>待收货</b><em>${user.orderCounts.toshipReceive}</em></a>
      <a href="orders.html?tab=done"><span class="quad-icon">${icon('message-circle')}</span><b>待评价</b><em>${user.orderCounts.toreview}</em></a>`;

    const recent = (await window.api.fetchOrders('all')).slice(0, 2);
    qs('[data-recent-orders]').innerHTML = recent.map((order) => `
      <a class="recent-order" href="orders.html">
        <img src="${order.items[0].img}" alt="${order.items[0].name}" />
        <div><b>${order.items[0].name}</b><span class="sub">${order.time} · ${order.store}</span></div>
        <span class="pill ${order.statusKey}">${order.status}</span>
      </a>`).join('');

    qs('[data-profile-form]').addEventListener('submit', (event) => {
      event.preventDefault();
      toast('原型演示：资料已保存');
    });
    qs('[data-security-link]')?.addEventListener('click', () => toast('原型演示：账户安全设置'));
  }

  const pages = {
    home: initHome,
    products: initProducts,
    product: initProduct,
    orders: initOrders,
    'after-sales': initAfterSales,
    profile: initProfile,
  };

  document.addEventListener('DOMContentLoaded', () => {
    bindAddCart();
    const page = document.body.dataset.page;
    if (pages[page]) {
      pages[page]().catch((error) => {
        console.error(error);
        toast('页面加载失败，请刷新重试');
      });
    }
  });
})();
