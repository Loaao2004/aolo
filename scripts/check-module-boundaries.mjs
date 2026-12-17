#!/usr/bin/env node
/**
 * Phase 3.1 / 3.3 模块边界检查（零依赖，Node 22）：
 * 1) 按模块依赖白名单扫描 aolo-backend/aolo-*\/src/main/java 下的 import com.aolo.*；
 * 2) 禁止跨模块 import 其他模块的 *.mapper.* / *.entity.*（aolo-admin、aolo-integration 及同域 auth→account 例外）。
 * Phase 3.3 起：账户域（aolo-account + aolo-auth）仅由 aolo-account-service 打包部署；
 * aolo-admin / aolo-integration / aolo-product / aolo-trade / aolo-notify-service 不得再依赖或直引账户域实现，
 * 只能经账户服务内部 API（HTTP）访问。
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
  trade: 'aolo-trade',
  integration: 'aolo-integration',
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
  'aolo-product': ['common', 'product'],
  'aolo-trade': ['common', 'trade'],
  // 适配器：product/trade 域内直连；账户域改走账户服务内部 API（不再依赖 aolo-account）
  'aolo-integration': ['common', 'product', 'trade', 'integration'],
  'aolo-notify-service': ['notify', 'common'],
  'aolo-gateway': ['gateway', 'common'],
  // admin 为 BFF 聚合层：允许跨 product/trade 域依赖；账户域仅经 integration HTTP 客户端（Phase 3.3 起禁止直依赖 account/auth）
  'aolo-admin': ['common', 'product', 'trade', 'integration', 'admin'],
};

// 允许跨模块 import mapper/entity 的例外（sourceModule -> targetModule）
const MAPPER_ENTITY_EXEMPTIONS = new Set([
  'aolo-admin->*', // BFF 聚合（看板/导出只读）
  'aolo-integration->*', // 端口适配器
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
