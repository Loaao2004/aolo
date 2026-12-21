# Apifox 同步说明

接口变更后，把后端实时 OpenAPI 同步到 Apifox 项目，避免前端联调时拿到旧契约。

## 基本信息

| 项 | 值 |
|---|---|
| Apifox 项目 ID | `9107065` |
| 目标目录 ID | `101089943` |
| 脚本 | `.tmp/apifox_sync.py`（本地文件，不入库） |
| 默认数据源 | `http://127.0.0.1:8082/v3/api-docs/all` |
| 回退数据源 | `docs/openapi-all.json` |

## 令牌

按顺序读取：

1. 环境变量 `APIFOX_TOKEN`
2. 本地文件 `.tmp/apifox_token.txt`

令牌和脚本都不要提交到 Git。

## 运行

```powershell
cd F:\Projects\aolo
$env:APIFOX_TOKEN = "<your-token>"
python .tmp\apifox_sync.py
```

也可以指定本地 OpenAPI 文件：

```powershell
python .tmp\apifox_sync.py docs\openapi-all.json
```

## 输出与判定

成功时输出 `endpointCreated / endpointUpdated / endpointFailed / schemaFailed` 等计数。

- `endpointFailed = 0` 且 `schemaFailed = 0` 才算同步成功。
- 脚本退出码 `0` 表示成功；`4` 表示有失败项；其他非 0 表示抓取或请求异常。

## 什么时候运行

- 新增、删除或修改 `/api/**` 接口后。
- 更新 `docs/openapi-all.json` 后。
- 前端开始联调某个模块前，确认 Apifox 已是最新。

## 最近一次同步

- 2026-12-21：OpenAPI 183 路径（新增平台运维监管 3 路径 4 操作：`GET /api/platform/ops/status`、`GET /api/platform/ops/alerts`、`POST/DELETE /api/platform/ops/embed-ticket`）；`endpointFailed=0`、`schemaFailed=0`（同步成功；复跑校验 269 schema 已存在、无失败）。
- 2026-12-08：OpenAPI 141 路径；`endpointCreated=81`、`endpointUpdated=36`、`endpointFailed=0`、`schemaFailed=0`。
