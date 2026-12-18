#!/usr/bin/env node
/**
 * Phase 3.1 / 3.3 / 3.4 / 3.5 模块边界检查（零依赖，Node 22）：
 * 1) 按模块依赖白名单扫描 aolo-backend/aolo-*\/src/main/java 下的 import com.aolo.*；
 * 2) 禁止跨模块 import 其他模块的 *.mapper.* / *.entity.*（aolo-integration 及同域 auth→account 例外）。
 * Phase 3.3：账户域（aolo-account + aolo-auth）仅由 aolo-account-service 打包部署，其余服务经 aolo-clients 的
 * AccountInternalClient HTTP 内部 API 访问；
 * Phase 3.4：商品域（aolo-product）仅由 aolo-product-service 打包部署，交易域经 aolo-clients 的 ProductInternalClient
 * HTTP 内部 API 访问（库存/商品/规格/隐藏分类）；
 * Phase 3.5：交易/资金域（aolo-trade + aolo-integration）仅由 aolo-trade-service 打包部署，aolo-admin 收敛为
 * BFF 聚合层（仅依赖 common + clients + 只读 SQL 聚合，不再依赖/直引 aolo-trade、aolo-integration）。
 * 违规时打印明细并 exit 1；通过时打印各模块统计并 exit 0。
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const backendDir = path.join(repoRoot, 'aolo-backend');

// 包根（com.aolo.<root>.*）→ 所属模块
const ROOT_TO_MODULE = {
  common: 'aolo-common',
  account: 'aolo-account',
  auth: 'aolo-auth',
  accountservice: 'aolo-account-service',
  product: 'aolo-product',
  productservice: 'aolo-product-service',
  trade: 'aolo-trade',
  tradeservice: 'aolo-trade-service',
  client: 'aolo-clients',
  integration: 'aolo-integration',
  registry: 'aolo-registry',
  notify: 'aolo-notify-service',
  gateway: 'aolo-gateway',
  admin: 'aolo-admin',
};

// 各模块允许 import 的 com.aolo.<root>
const ALLOWED_ROOTS = {
  'aolo-common': ['common'],
  'aolo-account': ['common', 'account'],
  'aolo-auth': ['common', 'account', 'auth'],
  // 账户域独立部署模块：唯一允许打包 account + auth 的模块（Phase 3.3）
  'aolo-account-service': ['account', 'auth', 'common', 'accountservice'],
  // 商品域独立部署模块：唯一允许打包 product 的模块（Phase 3.4）；账户域仅经 aolo-clients HTTP 客户端
  'aolo-product-service': ['product', 'common', 'client', 'productservice'],
  'aolo-product': ['common', 'product'],
  'aolo-trade': ['common', 'trade'],
  // 交易/资金域独立部署模块：唯一允许打包 aolo-trade + aolo-integration 的模块（Phase 3.5）；
  // 账户域/商品域仅经 aolo-clients HTTP 客户端（由 aolo-integration 端口适配器调用）
  'aolo-trade-service': ['trade', 'integration', 'common', 'client', 'tradeservice'],
  // 服务间内部 API HTTP 客户端（账户域/商品域），仅依赖 common
  'aolo-clients': ['common', 'client'],
  // 适配器：交易域端口适配（账户/商品域均经 aolo-clients HTTP 内部 API，不再依赖 aolo-account/aolo-product）
  'aolo-integration': ['common', 'trade', 'integration', 'client'],
  // Phase 4.2：Nacos 单机自注册共享模块（仅 nacos-client + Spring Boot 自动配置，不依赖任何 aolo-* 业务模块）
  'aolo-registry': ['registry'],
  'aolo-notify-service': ['notify', 'common'],
  'aolo-gateway': ['gateway', 'common'],
  // admin 为 BFF 聚合层（Phase 3.5 收敛后）：仅保留 common + clients + admin（看板/导出只读 SQL 聚合）；
  // 账户域/商品域/交易域实现模块均禁止依赖与直引
  'aolo-admin': ['common', 'client', 'admin'],
};

// 允许跨模块 import mapper/entity 的例外（sourceModule -> targetModule）
const MAPPER_ENTITY_EXEMPTIONS = new Set([
  'aolo-integration->*', // 端口适配器（trade 端口实现）
  'aolo-auth->aolo-account', // 同属未来账户域（Phase 3.3 合并）
]);

const IMPORT_RE = /^\s*import\s+(?:static\s+)?(com\.aolo\.[A-Za-z0-9_.*]+)\s*;/;
const PERSISTENCE_SEGMENTS = new Set(['mapper', 'entity']);

function walkJavaFiles(dir, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      walkJavaFiles(full, out);
    } else if (entry.isFile() && entry.name.endsWith('.java')) {
      out.push(full);
    }
  }
  return out;
}

function isExempt(sourceModule, targetModule) {
  return MAPPER_ENTITY_EXEMPTIONS.has(`${sourceModule}->*`)
    || MAPPER_ENTITY_EXEMPTIONS.has(`${sourceModule}->${targetModule}`);
}

function main() {
  const modules = fs.readdirSync(backendDir, { withFileTypes: true })
    .filter((e) => e.isDirectory() && e.name.startsWith('aolo-') && ALLOWED_ROOTS[e.name])
    .map((e) => e.name)
    .sort();

  const violations = [];
  const stats = new Map();

  for (const moduleName of modules) {
    const srcDir = path.join(backendDir, moduleName, 'src', 'main', 'java');
    if (!fs.existsSync(srcDir)) continue;
    const allowed = new Set(ALLOWED_ROOTS[moduleName]);
    const files = walkJavaFiles(srcDir);
    let importCount = 0;
    let violationCount = 0;

    for (const file of files) {
      const lines = fs.readFileSync(file, 'utf8').split(/\r?\n/);
      for (let i = 0; i < lines.length; i++) {
        const match = IMPORT_RE.exec(lines[i]);
        if (!match) continue;
        const segments = match[1].split('.');
        const targetRoot = segments[2];
        const targetModule = ROOT_TO_MODULE[targetRoot];
        if (!targetModule) continue;
        importCount++;
        const rel = path.relative(repoRoot, file).replaceAll('\\', '/');

        if (!allowed.has(targetRoot)) {
          violationCount++;
          violations.push(`${rel}:${i + 1} 禁止跨模块 import: ${lines[i].trim()}`
            + `（${moduleName} 仅允许 com.aolo.{${[...allowed].join(',')}}）`);
          continue;
        }
        const crossModule = targetModule !== moduleName;
        const exposesPersistence = segments.slice(3, -1).some((seg) => PERSISTENCE_SEGMENTS.has(seg));
        if (crossModule && exposesPersistence && !isExempt(moduleName, targetModule)) {
          violationCount++;
          violations.push(`${rel}:${i + 1} 禁止跨模块直引 mapper/entity: ${lines[i].trim()}`);
        }
      }
    }
    stats.set(moduleName, { files: files.length, importCount, violationCount });
  }

  console.log('== 模块边界检查（Phase 3.1） ==');
  for (const [moduleName, stat] of stats) {
    console.log(`- ${moduleName}: ${stat.files} 个源文件, ${stat.importCount} 处 com.aolo.* import, 违规 ${stat.violationCount}`);
  }
  if (violations.length > 0) {
    console.error(`\n发现 ${violations.length} 处模块边界违规：`);
    for (const v of violations) console.error(`  ${v}`);
    process.exit(1);
  }
  console.log('模块边界检查通过：无跨模块 import 违规。');
}

main();
