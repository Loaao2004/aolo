param(
    [string]$MySqlHome = '',
    [string]$DbUser = 'root',
    [string]$DbPassword = '123456',
    [string]$Database = 'aolo',
    [string]$BackupDir = '',
    [switch]$NoBackup,
    [switch]$NoPause
)

$ErrorActionPreference = 'Stop'

$project = Split-Path -Parent $PSScriptRoot
if (-not $BackupDir) { $BackupDir = Join-Path $project '.tmp' }

$schemaFiles = @(
    'aolo_v1_schema.sql',
    'v2_payment.sql',
    'v2_after_sale.sql',
    'v2_coupon.sql',
    'v2_review.sql',
    'v2_banner.sql',
    'v2_seckill.sql',
    'v2_rbac.sql',
    'v2_governance.sql',
    'v2_freight.sql',
    'v2_dashboard_export.sql',
    'v2_fund.sql',
    'v3_sla_config.sql',
    'v4_notify_domain.sql',
    'v6_ops_monitor.sql'
)

$expected = [ordered]@{
    merchants   = 36
    products    = 1290
    on_sale     = 1260
    skus        = 2691
    orders      = 360
    after_sales = 73
    members     = 9
    categories  = 167
}

function Resolve-MySqlTool([string]$name) {
    if ($MySqlHome) {
        $candidate = Join-Path $MySqlHome "$name.exe"
        if (Test-Path $candidate) { return $candidate }
    }
    $cmd = Get-Command "$name.exe" -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $fallback = "F:\MySql\MySQL\MySQL Server 8.0\bin\$name.exe"
    if (Test-Path $fallback) { return $fallback }
    throw "Cannot find $name.exe; pass -MySqlHome <mysql bin dir>"
}

$mysql = Resolve-MySqlTool 'mysql'
$mysqldump = Resolve-MySqlTool 'mysqldump'

Write-Host '===================================='
Write-Host ' Aolo Local DB Sync (same seed as Docker)'
Write-Host '===================================='

$oldPwd = $env:MYSQL_PWD
$env:MYSQL_PWD = $DbPassword

function Invoke-MySqlFile([string]$path) {
    & $mysql "--user=$DbUser" --default-character-set=utf8mb4 -D $Database -e "SOURCE $($path -replace '\\','/')"
    if ($LASTEXITCODE -ne 0) { throw "Failed: $path (exit $LASTEXITCODE)" }
}

function Invoke-MySqlText([string]$sql) {
    & $mysql "--user=$DbUser" --default-character-set=utf8mb4 -D $Database -N -B -e $sql
    if ($LASTEXITCODE -ne 0) { throw "SQL failed: $sql" }
}

try {
    # 1. Backup
    if (-not $NoBackup) {
        New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null
        $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
        $backupFile = Join-Path $BackupDir "backup-$Database-$stamp.sql"
        Write-Host "[1/4] Backup current DB -> $backupFile"
        & $mysqldump "--user=$DbUser" --single-transaction --default-character-set=utf8mb4 --routines --triggers --databases $Database --result-file=$backupFile
        if ($LASTEXITCODE -ne 0 -or -not (Test-Path $backupFile)) { throw "Backup failed (exit $LASTEXITCODE)" }
    } else {
        Write-Host '[1/4] Skip backup (-NoBackup)'
    }

    # 2. Recreate database（含 Phase 3.2 通知域 schema 与 Phase 3.6 三域/BFF 视图 schema）
    Write-Host "[2/4] Recreate database $Database (utf8mb4) + domain schemas"
    & $mysql "--user=$DbUser" --default-character-set=utf8mb4 -e "DROP DATABASE IF EXISTS $Database; CREATE DATABASE $Database DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci; DROP DATABASE IF EXISTS aolo_notify; DROP DATABASE IF EXISTS aolo_account; DROP DATABASE IF EXISTS aolo_product; DROP DATABASE IF EXISTS aolo_trade; DROP DATABASE IF EXISTS aolo_bff;"
    if ($LASTEXITCODE -ne 0) { throw "DROP/CREATE failed (exit $LASTEXITCODE)" }

    # 3. Schema + demo seed + after-sale backfill + Phase 3.6 分域 schema 迁移（same order as Docker init）
    Write-Host '[3/4] Import schema + demo seed + after-sale backfill + domain schemas'
    foreach ($f in $schemaFiles) {
        Invoke-MySqlFile (Join-Path $project "db\$f")
    }
    Invoke-MySqlFile (Join-Path $project 'docker\mysql-init\02-demo-data.sql')
    Invoke-MySqlFile (Join-Path $project 'docker\mysql-init\03-after-sale-audit-backfill.sql')
    Invoke-MySqlFile (Join-Path $project 'docker\mysql-init\04-fund-init.sql')
    Invoke-MySqlFile (Join-Path $project 'db\v5_domain_schemas.sql')

    # 4. Verify against Docker baseline（Phase 3.6 起从分域 schema 校验，与各服务数据源一致）
    Write-Host '[4/4] Verify counts'
    $sql = @"
SELECT
  (SELECT COUNT(*) FROM aolo_account.merchant) AS merchants,
  (SELECT COUNT(*) FROM aolo_product.product) AS products,
  (SELECT COUNT(*) FROM aolo_product.product WHERE sale_status = 'ON_SALE') AS on_sale,
  (SELECT COUNT(*) FROM aolo_product.product_sku) AS skus,
  (SELECT COUNT(*) FROM aolo_trade.order_main) AS orders,
  (SELECT COUNT(*) FROM aolo_trade.after_sale) AS after_sales,
  (SELECT COUNT(*) FROM aolo_account.member) AS members,
  (SELECT COUNT(*) FROM aolo_product.category) AS categories;
"@
    $line = (Invoke-MySqlText $sql) | Select-Object -First 1
    $values = $line -split "`t"
    $keys = @($expected.Keys)
    $failed = 0
    for ($i = 0; $i -lt $keys.Count; $i++) {
        $k = $keys[$i]
        $actual = [int]$values[$i]
        $ok = $actual -eq $expected[$k]
        if (-not $ok) { $failed++ }
        $mark = 'OK'
        if (-not $ok) { $mark = 'MISMATCH' }
        Write-Host ("  {0,-12} {1,6}  (expected {2,6})  {3}" -f $k, $actual, $expected[$k], $mark)
    }

    if ($failed -gt 0) {
        Write-Host 'Count mismatch against baseline. Check seed files.'
        exit 1
    }
    Write-Host ''
    Write-Host 'Done. Restart local backend if it is running (to clear cache). Docker untouched.'
} finally {
    if ($null -eq $oldPwd) { Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue } else { $env:MYSQL_PWD = $oldPwd }
}

if (-not $NoPause) {
    Write-Host 'Press Enter to close this window...'
    Read-Host | Out-Null
}
