/* Aolo 平台管理 V3.3 · 共享 App Shell（纯静态，无框架 / 无构建 / 无网络请求）
 * 职责：
 *   1) 注入 Lucide 风格图标 sprite；
 *   2) 侧边栏注入 [data-shell-side]，顶栏注入 [data-shell-top]；
 *   3) 依据 body[data-page] 或文件名决定侧栏高亮；
 *   4) 顶栏下拉（通知 / 头像）与 ≤1023px 抽屉侧栏、Tabs、全选联动；
 *   5) 暴露 window.Aolo = { icon, money, esc, pill, page, meta } 供各页渲染使用。
 * 约定：页面不得复制侧栏 / 顶栏结构，只保留空容器。
 */
(function () {
  'use strict';

  const ICONS = {
    search: '<circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/>',
    bell: '<path d="M10.268 21a2 2 0 0 0 3.464 0"/><path d="M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.41 5.956-2.738 7.326"/>',
    'chevron-down': '<path d="m6 9 6 6 6-6"/>',
    'chevron-right': '<path d="m9 18 6-6-6-6"/>',
    'chevron-left': '<path d="m15 18-6-6 6-6"/>',
    menu: '<path d="M4 6h16"/><path d="M4 12h16"/><path d="M4 18h16"/>',
    x: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
    dashboard: '<rect width="7" height="9" x="3" y="3" rx="1"/><rect width="7" height="5" x="14" y="3" rx="1"/><rect width="7" height="9" x="14" y="12" rx="1"/><rect width="7" height="5" x="3" y="16" rx="1"/>',
    package: '<path d="M11 21.73a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73z"/><path d="M12 22V12"/><path d="m3.3 7 7.7 4.5 7.7-4.5"/>',
    truck: '<path d="M14 18V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v11a1 1 0 0 0 1 1h2"/><path d="M15 18H9"/><path d="M19 18h2a1 1 0 0 0 1-1v-3.65a1 1 0 0 0-.22-.624l-3.48-4.35A1 1 0 0 0 17.52 8H14"/><circle cx="17" cy="18" r="2"/><circle cx="7" cy="18" r="2"/>',
    'refresh-ccw': '<path d="M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16"/><path d="M16 16h5v5"/>',
    users: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
    user: '<path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>',
    'user-check': '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><polyline points="16 11 18 13 22 9"/>',
    settings: '<path d="M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z"/><circle cx="12" cy="12" r="3"/>',
    store: '<path d="M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8"/><path d="M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    'log-out': '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" x2="9" y1="12" y2="12"/>',
    plus: '<path d="M5 12h14"/><path d="M12 5v14"/>',
    'alert-circle': '<circle cx="12" cy="12" r="10"/><line x1="12" x2="12" y1="8" y2="12"/><line x1="12" x2="12.01" y1="16" y2="16"/>',
    'alert-triangle': '<path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3"/><path d="M12 9v4"/><path d="M12 17h.01"/>',
    'check-circle': '<path d="M21.801 10A10 10 0 1 1 17 3.335"/><path d="m9 11 3 3L22 4"/>',
    check: '<path d="M20 6 9 17l-5-5"/>',
    clock: '<circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/>',
    timer: '<line x1="10" x2="14" y1="2" y2="2"/><line x1="12" x2="15" y1="14" y2="11"/><circle cx="12" cy="14" r="8"/>',
    'trending-up': '<polyline points="22 7 13.5 15.5 8.5 10.5 2 17"/><polyline points="16 7 22 7 22 13"/>',
    'trending-down': '<polyline points="22 17 13.5 8.5 8.5 13.5 2 7"/><polyline points="16 17 22 17 22 11"/>',
    wallet: '<path d="M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3v3a1 1 0 0 1-1 1H5a2 2 0 0 1-2-2V5"/><path d="M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4"/>',
    bag: '<path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4Z"/><path d="M3 6h18"/><path d="M16 10a4 4 0 0 1-8 0"/>',
    tag: '<path d="M12.586 2.586A2 2 0 0 0 11.172 2H4a2 2 0 0 0-2 2v7.172a2 2 0 0 0 .586 1.414l8.704 8.704a2.426 2.426 0 0 0 3.42 0l6.58-6.58a2.426 2.426 0 0 0 0-3.42z"/><circle cx="7.5" cy="7.5" r=".5" fill="currentColor"/>',
    ticket: '<path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/><path d="M13 5v2"/><path d="M13 17v2"/><path d="M13 11v2"/>',
    shield: '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/>',
    'arrow-right': '<path d="M5 12h14"/><path d="m12 5 7 7-7 7"/>',
    download: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" x2="12" y1="15" y2="3"/>',
    'external-link': '<path d="M15 3h6v6"/><path d="M10 14 21 3"/><path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/>',
    star: '<polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/>',
    filter: '<polygon points="22 3 2 3 10 12.46 10 19 14 21 14 12.46 22 3"/>',
    eye: '<path d="M2.06 12.35a1 1 0 0 1 0-.7 10.75 10.75 0 0 1 19.88 0 1 1 0 0 1 0 .7 10.75 10.75 0 0 1-19.88 0"/><circle cx="12" cy="12" r="3"/>',
    ban: '<circle cx="12" cy="12" r="10"/><path d="m4.9 4.9 14.2 14.2"/>',
    key: '<path d="m15.5 7.5 3 3L22 7l-3-3"/><path d="m21 2-9.6 9.6"/><circle cx="7.5" cy="15.5" r="5.5"/>',
    lock: '<rect width="18" height="11" x="3" y="11" rx="2" ry="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>',
    sliders: '<line x1="21" x2="14" y1="4" y2="4"/><line x1="10" x2="3" y1="4" y2="4"/><line x1="21" x2="12" y1="12" y2="12"/><line x1="8" x2="3" y1="12" y2="12"/><line x1="21" x2="16" y1="20" y2="20"/><line x1="12" x2="3" y1="20" y2="20"/><line x1="14" x2="14" y1="2" y2="6"/><line x1="8" x2="8" y1="10" y2="14"/><line x1="16" x2="16" y1="18" y2="22"/>',
    calendar: '<path d="M8 2v4"/><path d="M16 2v4"/><rect width="18" height="18" x="3" y="4" rx="2"/><path d="M3 10h18"/>',
    info: '<circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/>',
    sparkles: '<path d="m12 3-1.9 5.8a2 2 0 0 1-1.3 1.3L3 12l5.8 1.9a2 2 0 0 1 1.3 1.3L12 21l1.9-5.8a2 2 0 0 1 1.3-1.3L21 12l-5.8-1.9a2 2 0 0 1-1.3-1.3Z"/>',
    building: '<rect width="16" height="20" x="4" y="2" rx="2" ry="2"/><path d="M9 22v-4h6v4"/><path d="M8 6h.01"/><path d="M16 6h.01"/><path d="M12 6h.01"/><path d="M12 10h.01"/><path d="M12 14h.01"/><path d="M16 10h.01"/><path d="M16 14h.01"/><path d="M8 10h.01"/><path d="M8 14h.01"/>',
    clipboard: '<rect width="8" height="4" x="8" y="2" rx="1"/><path d="M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2"/><path d="m9 14 2 2 4-4"/>',
    scale: '<path d="m16 16 3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1Z"/><path d="m2 16 3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1Z"/><path d="M7 21h10"/><path d="M12 3v18"/><path d="M3 7h2c2 0 5-1 7-2 2 1 5 2 7 2h2"/>',
    gavel: '<path d="m14 13-7.5 7.5a2.12 2.12 0 0 1-3-3L11 10"/><path d="m16 16 6-6"/><path d="m8 8 6-6"/><path d="m9 7 8 8"/><path d="m21 11-8-8"/>',
    'git-branch': '<line x1="6" x2="6" y1="3" y2="15"/><circle cx="18" cy="6" r="3"/><circle cx="6" cy="18" r="3"/><path d="M18 9a9 9 0 0 1-9 9"/>',
    'file-text': '<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v5h5"/><path d="M10 9H8"/><path d="M16 13H8"/><path d="M16 17H8"/>',
    image: '<rect width="18" height="18" x="3" y="3" rx="2" ry="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21"/>',
    flame: '<path d="M8.5 14.5A2.5 2.5 0 0 0 11 12c0-1.38-.5-2-1-3-1.072-2.143-.224-4.054 2-6 .5 2.5 2 4.9 4 6.5 2 1.6 3 3.5 3 5.5a7 7 0 1 1-14 0c0-1.153.433-2.294 1-3a2.5 2.5 0 0 0 2.5 2.5z"/>',
    percent: '<line x1="19" x2="5" y1="5" y2="19"/><circle cx="6.5" cy="6.5" r="2.5"/><circle cx="17.5" cy="17.5" r="2.5"/>',
    coins: '<circle cx="8" cy="8" r="6"/><path d="M18.09 10.37A6 6 0 1 1 10.34 18"/><path d="M7 6h1v4"/><path d="m16.71 13.88.7.71-2.82 2.82"/>',
    inbox: '<polyline points="22 12 16 12 14 15 10 15 8 12 2 12"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
    heart: '<path d="M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z"/>',
    shirt: '<path d="M20.38 3.46 16 2a4 4 0 0 1-8 0L3.62 3.46a2 2 0 0 0-1.34 2.23l.58 3.47a1 1 0 0 0 .99.84H6v10a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V10h2.15a1 1 0 0 0 .99-.84l.58-3.47a2 2 0 0 0-1.34-2.23z"/>',
    activity: '<path d="M22 12h-4l-3 9L9 3l-3 9H2"/>',
    anchor: '<path d="M12 22V8"/><path d="M5 12H2a10 10 0 0 0 20 0h-3"/><circle cx="12" cy="5" r="3"/>',
    'more-horizontal': '<circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/><circle cx="5" cy="12" r="1"/>',
    'x-circle': '<circle cx="12" cy="12" r="10"/><path d="m15 9-6 6"/><path d="m9 9 6 6"/>',
    'zoom-in': '<circle cx="11" cy="11" r="8"/><line x1="21" x2="16.65" y1="21" y2="16.65"/><line x1="11" x2="11" y1="8" y2="14"/><line x1="8" x2="14" y1="11" y2="11"/>',
    'map-pin': '<path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z"/><circle cx="12" cy="10" r="3"/>',
    phone: '<path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7A2 2 0 0 1 22 16.92z"/>',
    send: '<path d="m22 2-7 20-4-9-9-4Z"/><path d="M22 2 11 13"/>',
    'chevrons-down': '<path d="m7 6 5 5 5-5"/><path d="m7 13 5 5 5-5"/>',
    'chevrons-up': '<path d="m7 20 5-5 5 5"/><path d="m7 13 5-5 5 5"/>',
    printer: '<path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2"/><path d="M6 9V3h12v6"/><rect width="12" height="8" x="6" y="14" rx="1"/>',
  };

  /* ---------- 图标 sprite ---------- */
  const sprite = document.createElement('div');
  sprite.id = 'icon-sprite';
  sprite.setAttribute('aria-hidden', 'true');
  sprite.style.cssText = 'position:absolute;width:0;height:0;overflow:hidden';
  sprite.innerHTML = '<svg>' +
    Object.keys(ICONS).map((name) =>
      `<symbol id="i-${name}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">${ICONS[name]}</symbol>`
    ).join('') + '</svg>';
  document.body.insertBefore(sprite, document.body.firstChild);

  function icon(name, cls) {
    return `<svg class="ic${cls ? ' ' + cls : ''}" aria-hidden="true"><use href="#i-${name}"></use></svg>`;
  }

  /* ---------- 页面元信息 / 菜单 ---------- */
  const PAGES = {
    home: { title: '数据看板', crumb: '治理', file: 'index.html' },
    merchants: { title: '商家审核', crumb: '治理', file: 'merchants.html' },
    'product-audits': { title: '商品审核', crumb: '治理', file: 'product-audits.html' },
    orders: { title: '订单监管', crumb: '交易', file: 'orders.html' },
    'after-sales': { title: '售后监管', crumb: '交易', file: 'after-sales.html' },
    categories: { title: '分类管理', crumb: '运营', file: 'categories.html' },
    roles: { title: '角色权限', crumb: '权限', file: 'roles.html' },
  };

  const NAV = [
    {
      group: '治理',
      items: [
        { key: 'home', label: '数据看板', icon: 'dashboard', href: 'index.html' },
        { key: 'merchants', label: '商家审核', icon: 'building', href: 'merchants.html', count: 3 },
        { key: 'product-audits', label: '商品审核', icon: 'clipboard', href: 'product-audits.html', count: 7 },
        { key: 'penalties', label: '违规处罚', icon: 'ban', href: '#', count: 2 },
        { key: 'audit-history', label: '审核历史', icon: 'file-text', href: '#' },
      ],
    },
    {
      group: '交易',
      items: [
        { key: 'orders', label: '订单监管', icon: 'truck', href: 'orders.html' },
        { key: 'after-sales', label: '售后监管', icon: 'scale', href: 'after-sales.html', count: 1 },
        { key: 'commissions', label: '佣金管理', icon: 'wallet', href: '#' },
      ],
    },
    {
      group: '运营',
      items: [
        { key: 'categories', label: '分类管理', icon: 'git-branch', href: 'categories.html' },
        { key: 'coupons', label: '优惠券', icon: 'ticket', href: '#' },
        { key: 'banners', label: '首页 Banner', icon: 'image', href: '#' },
        { key: 'seckill', label: '限时秒杀', icon: 'flame', href: '#' },
      ],
    },
    {
      group: '权限',
      items: [
        { key: 'roles', label: '角色权限', icon: 'key', href: 'roles.html' },
        { key: 'platform-accounts', label: '平台账号', icon: 'users', href: '#' },
        { key: 'audit-logs', label: '审计日志', icon: 'shield', href: '#' },
      ],
    },
  ];

  /* 高亮：优先 body[data-page]，其次按文件名兜底 */
  function resolvePage() {
    const explicit = document.body.getAttribute('data-page');
    if (explicit && PAGES[explicit]) return explicit;
    const file = (location.pathname.split('/').pop() || 'index.html').toLowerCase();
    const map = {
      'index.html': 'home', '': 'home',
      'merchants.html': 'merchants',
      'product-audits.html': 'product-audits',
      'orders.html': 'orders',
      'after-sales.html': 'after-sales',
      'categories.html': 'categories',
      'roles.html': 'roles',
    };
    return map[file] || 'home';
  }

  const page = resolvePage();
  const meta = PAGES[page] || { title: '数据看板', crumb: '治理' };
  const user = (window.DB && window.DB.admin) || { displayName: '周砚', username: 'zhouyan', roleName: '超级管理员' };
  const notices = (window.DB && window.DB.notifications) || [];
  const unread = notices.filter((n) => n.unread).length;

  /* ---------- 侧边栏 ---------- */
  const navHtml = NAV.map((group) => `
    <div class="nav-group">
      <div class="nav-group-title">${group.group}</div>
      ${group.items.map((item) => `
        <a class="nav-item${item.key === page ? ' is-active' : ''}" href="${item.href}"
           ${item.key === page ? 'aria-current="page"' : ''}
           ${item.href === '#' ? 'title="本样板未覆盖该页"' : ''}>
          ${icon(item.icon)}
          <span>${item.label}</span>
          ${item.count ? `<span class="nav-count">${item.count}</span>` : ''}
        </a>`).join('')}
    </div>`).join('');

  const sideHtml = `
    <div class="side-brand">
      <div class="brand-mark">A</div>
      <div>
        <div class="brand-word">Aolo</div>
        <span class="brand-sub">平台治理中枢</span>
      </div>
    </div>
    <nav class="side-nav" aria-label="主导航">${navHtml}</nav>
    <div class="side-foot">
      <div class="side-tip">
        ${icon('shield')} <b>治理队列 13 项</b><br />
        商家 3 · 商品 7 · 仲裁 1 · 违规 2
      </div>
      <div class="side-meta"><i></i>PROD · v3.3</div>
    </div>`;

  const sideMount = document.querySelector('[data-shell-side]');
  if (sideMount) {
    sideMount.innerHTML = sideHtml;
    if (!sideMount.getAttribute('aria-label')) sideMount.setAttribute('aria-label', '平台治理导航');
  }

  /* ---------- 顶栏 ---------- */
  const noticeHtml = `
    <div class="user-menu">
      <button class="icon-btn" type="button" data-dropdown="notice-dd" aria-label="通知（${unread} 条未读）" aria-haspopup="menu" aria-expanded="false">
        ${icon('bell')}
        ${unread ? '<span class="dot" aria-hidden="true"></span>' : ''}
      </button>
      <div class="dropdown" id="notice-dd" role="menu" style="min-width:308px">
        <div class="dropdown-head"><span>治理通知 · ${unread} 条未读</span><a class="card-link" href="#">全部已读</a></div>
        ${notices.map((n) => `
          <a class="dropdown-item${n.unread ? ' unread' : ''}" href="${n.href || '#'}">
            ${icon('info')}<b>${n.title}</b><time>${n.time}</time>
          </a>`).join('')}
        <div class="dropdown-sep" role="separator"></div>
        <a class="dropdown-link" href="#">${icon('bell')}进入通知中心</a>
      </div>
    </div>`;

  const userHtml = `
    <div class="user-menu">
      <button class="user-trigger" type="button" data-dropdown="user-dd" aria-haspopup="menu" aria-expanded="false">
        <span class="avatar" aria-hidden="true">${(user.displayName || '平').slice(0, 1)}</span>
        <span class="user-meta" style="text-align:left">
          <b>${user.displayName}</b>
          <span>${user.roleName}</span>
        </span>
        ${icon('chevron-down')}
      </button>
      <div class="dropdown" id="user-dd" role="menu">
        <div class="dropdown-head"><span>${user.username}</span><span>${user.roleName}</span></div>
        <a class="dropdown-link" href="#">${icon('user')}个人中心</a>
        <a class="dropdown-link" href="roles.html">${icon('key')}角色权限</a>
        <a class="dropdown-link" href="#">${icon('shield')}审计日志</a>
        <div class="dropdown-sep" role="separator"></div>
        <a class="dropdown-link danger" href="#">${icon('log-out')}退出登录</a>
      </div>
    </div>`;

  const topHtml = `
    <button class="menu-btn" type="button" data-drawer-open aria-label="打开导航">${icon('menu')}</button>
    <div class="topbar-left">
      <nav class="crumb" aria-label="面包屑">
        <b>平台治理</b>
        ${icon('chevron-right')}
        <span>${meta.crumb}</span>
      </nav>
      <span class="page-name">${meta.title}</span>
    </div>
    <div class="topbar-right">
      <span class="env-badge"><i></i>PROD</span>
      <label class="g-search">
        ${icon('search')}
        <input type="search" placeholder="搜索商家 / 商品 / 订单号" aria-label="全局搜索" />
        <kbd>⌘K</kbd>
      </label>
      ${noticeHtml}
      ${userHtml}
    </div>`;

  const topMount = document.querySelector('[data-shell-top]');
  if (topMount) topMount.innerHTML = topHtml;

  if (document.title && document.title.indexOf('·') === -1) {
    document.title = `${meta.title} · Aolo 平台管理`;
  }

  /* ---------- 交互：下拉 / 抽屉 / Tabs / 全选 ---------- */
  function closeAll(except) {
    document.querySelectorAll('.dropdown.is-open').forEach((el) => {
      if (el !== except) el.classList.remove('is-open');
    });
    document.querySelectorAll('[data-dropdown]').forEach((btn) => {
      const target = document.getElementById(btn.getAttribute('data-dropdown'));
      if (target && target !== except) btn.setAttribute('aria-expanded', 'false');
    });
  }

  document.addEventListener('click', (event) => {
    const trigger = event.target.closest('[data-dropdown]');
    if (trigger) {
      event.preventDefault();
      const target = document.getElementById(trigger.getAttribute('data-dropdown'));
      if (!target) return;
      const willOpen = !target.classList.contains('is-open');
      closeAll(target);
      target.classList.toggle('is-open', willOpen);
      trigger.setAttribute('aria-expanded', String(willOpen));
      return;
    }
    if (!event.target.closest('.dropdown')) closeAll(null);
  });

  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') {
      closeAll(null);
      closeDrawer();
    }
  });

  /* 抽屉（≤1023px） */
  const mask = document.createElement('div');
  mask.className = 'mask';
  mask.setAttribute('data-drawer-close', '');
  document.body.appendChild(mask);

  function openDrawer() {
    const side = document.querySelector('.side');
    if (!side) return;
    side.classList.add('is-open');
    mask.classList.add('is-open');
    document.body.classList.add('no-scroll');
  }
  function closeDrawer() {
    const side = document.querySelector('.side');
    if (side) side.classList.remove('is-open');
    mask.classList.remove('is-open');
    document.body.classList.remove('no-scroll');
  }
  document.addEventListener('click', (event) => {
    if (event.target.closest('[data-drawer-open]')) openDrawer();
    if (event.target.closest('[data-drawer-close]')) closeDrawer();
  });

  /* Tabs 仅切换视觉态（样板无路由，过滤逻辑由页面自行绑定） */
  document.addEventListener('click', (event) => {
    const tab = event.target.closest('[data-tabs] .tab');
    if (!tab) return;
    tab.parentElement.querySelectorAll('.tab').forEach((el) => {
      el.classList.remove('is-active');
      el.setAttribute('aria-selected', 'false');
    });
    tab.classList.add('is-active');
    tab.setAttribute('aria-selected', 'true');
  });

  /* 全选 + 已选数量回填 */
  function syncSelection() {
    const boxes = Array.from(document.querySelectorAll('[data-row-check]'));
    const checked = boxes.filter((box) => box.checked).length;
    document.querySelectorAll('[data-selected-count]').forEach((el) => {
      el.textContent = String(checked);
    });
    document.querySelectorAll('[data-check-all]').forEach((box) => {
      box.checked = boxes.length > 0 && checked === boxes.length;
      box.indeterminate = checked > 0 && checked < boxes.length;
    });
    document.querySelectorAll('[data-bulk-actions] .btn').forEach((btn) => {
      const off = checked === 0;
      btn.classList.toggle('is-disabled', off);
      btn.setAttribute('aria-disabled', String(off));
    });
  }
  document.addEventListener('change', (event) => {
    if (event.target.matches('[data-check-all]')) {
      document.querySelectorAll('[data-row-check]').forEach((box) => {
        box.checked = event.target.checked;
      });
    }
    if (event.target.matches('[data-check-all], [data-row-check]')) syncSelection();
  });
  document.addEventListener('DOMContentLoaded', syncSelection);

  /* ---------- 公共格式化 ---------- */
  function money(value, digits) {
    const n = Number(value) || 0;
    return n.toLocaleString('zh-CN', {
      minimumFractionDigits: digits == null ? 2 : digits,
      maximumFractionDigits: digits == null ? 2 : digits,
    });
  }
  function esc(str) {
    return String(str == null ? '' : str).replace(/[&<>"']/g, (c) => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
    }[c]));
  }
  function pill(text, tone) {
    return `<span class="pill${tone ? ' ' + tone : ''}">${esc(text)}</span>`;
  }

  window.Aolo = { icon, money, esc, pill, page, meta, syncSelection };
})();
