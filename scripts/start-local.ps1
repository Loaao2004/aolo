param(
    [switch]$NoPause
)

$ErrorActionPreference = 'SilentlyContinue'

$project  = 'F:\Projects\aolo'
$java     = 'F:\JAVA_Home\Java\jdk-17\bin\java.exe'
$jar      = Join-Path $project 'aolo-backend\aolo-admin\target\aolo-admin-0.0.1-SNAPSHOT.jar'
$redisDir = 'F:\Redis\Redis-8.10.3-Windows-x64-msys2'
$npm      = 'C:\Program Files\nodejs\npm.cmd'

function Test-Port([int]$port) {
    $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    return [bool]$conn
}

Write-Host '===================================='
Write-Host ' Aolo Local Environment Launcher'
Write-Host '===================================='

# 1. MySQL
$mysql = Get-Service MySQL80 -ErrorAction SilentlyContinue
if ($mysql) {
    if ($mysql.Status -ne 'Running') {
        Write-Host '[MySQL] starting service MySQL80...'
        try {
            Start-Service MySQL80
            Write-Host '[MySQL] started'
        } catch {
            Write-Host '[MySQL] failed to start. Try running this shortcut as administrator.'
        }
    } else {
        Write-Host '[MySQL] already running'
    }
} else {
    Write-Host '[MySQL] service MySQL80 not found'
}

# 2. Redis
if (Test-Port 6379) {
    Write-Host '[Redis] already running'
} else {
    Write-Host '[Redis] starting...'
    $redisExe = Join-Path $redisDir 'redis-server.exe'
    if (Test-Path $redisExe) {
        Start-Process -FilePath $redisExe -ArgumentList 'redis.conf' -WorkingDirectory $redisDir -WindowStyle Minimized
    } else {
        Write-Host "[Redis] not found: $redisExe"
    }
}

# 3. Account service（Phase 3.3：账户域独立服务，端口 8084；backend/notify 经内部 API 访问）
$accountJar = Join-Path $project 'aolo-backend\aolo-account-service\target\aolo-account-service-0.0.1-SNAPSHOT.jar'
if (Test-Port 8084) {
    Write-Host '[Account] already running on 8084'
} else {
    if (Test-Path $accountJar) {
        Write-Host '[Account] starting jar...'
        Start-Process -FilePath $java -ArgumentList @('-jar', $accountJar) -WorkingDirectory (Join-Path $project 'aolo-backend') -WindowStyle Minimized
    } else {
        Write-Host "[Account] jar not found: $accountJar"
        Write-Host '[Account] run "mvn -q -DskipTests package" in aolo-backend first.'
    }
}

# 3.1 Product service（Phase 3.4：商品域独立服务，端口 8085；backend/trade 经内部 API 访问）
$productJar = Join-Path $project 'aolo-backend\aolo-product-service\target\aolo-product-service-0.0.1-SNAPSHOT.jar'
if (Test-Port 8085) {
    Write-Host '[Product] already running on 8085'
} else {
    if (Test-Path $productJar) {
        Write-Host '[Product] starting jar...'
        Start-Process -FilePath $java -ArgumentList @('-jar', $productJar) -WorkingDirectory (Join-Path $project 'aolo-backend') -WindowStyle Minimized
    } else {
        Write-Host "[Product] jar not found: $productJar"
        Write-Host '[Product] run "mvn -q -DskipTests package" in aolo-backend first.'
    }
}

# 3.1.1 Trade service（Phase 3.5：交易/资金域独立服务，端口 8086；购物车/订单/支付/售后/资金/营销）
$tradeJar = Join-Path $project 'aolo-backend\aolo-trade-service\target\aolo-trade-service-0.0.1-SNAPSHOT.jar'
if (Test-Port 8086) {
    Write-Host '[Trade] already running on 8086'
} else {
    if (Test-Path $tradeJar) {
        Write-Host '[Trade] starting jar...'
        Start-Process -FilePath $java -ArgumentList @('-jar', $tradeJar) -WorkingDirectory (Join-Path $project 'aolo-backend') -WindowStyle Minimized
    } else {
        Write-Host "[Trade] jar not found: $tradeJar"
        Write-Host '[Trade] run "mvn -q -DskipTests package" in aolo-backend first.'
    }
}

# 3.2 Backend
if (Test-Port 8082) {
    Write-Host '[Backend] already running on 8082'
} else {
    if (Test-Path $jar) {
        Write-Host '[Backend] starting jar...'
        Start-Process -FilePath $java -ArgumentList @('-jar', $jar) -WorkingDirectory (Join-Path $project 'aolo-backend') -WindowStyle Minimized
    } else {
        Write-Host "[Backend] jar not found: $jar"
        Write-Host '[Backend] run "mvn -q -DskipTests package" in aolo-backend first.'
    }
}

# 3.2 Notify service（方案 B：通知微服务，WS 推送 + 通知域 REST，端口 8083）
$notifyJar = Join-Path $project 'aolo-backend\aolo-notify-service\target\aolo-notify-service-0.0.1-SNAPSHOT.jar'
if (Test-Port 8083) {
    Write-Host '[Notify] already running on 8083'
} else {
    if (Test-Path $notifyJar) {
        Write-Host '[Notify] starting jar...'
        Start-Process -FilePath $java -ArgumentList @('-jar', $notifyJar) -WorkingDirectory (Join-Path $project 'aolo-backend') -WindowStyle Minimized
    } else {
        Write-Host "[Notify] jar not found: $notifyJar"
        Write-Host '[Notify] run "mvn -q -DskipTests package" in aolo-backend first.'
    }
}

# 3.3 Gateway（方案 B：独立 API 网关，端口 8081；dev 默认转发 127.0.0.1:8082 / 127.0.0.1:8083 / 127.0.0.1:8084）
$gatewayJar = Join-Path $project 'aolo-backend\aolo-gateway\target\aolo-gateway-0.0.1-SNAPSHOT.jar'
# Phase 4.1：网关统一鉴权需要本机 Redis 配置（application-dev.yml，gitignored）
$gatewayDevYml = Join-Path $project 'aolo-backend\aolo-gateway\src\main\resources\application-dev.yml'
if (-not (Test-Path $gatewayDevYml)) {
    Write-Host '[Gateway] WARN: aolo-gateway/src/main/resources/application-dev.yml missing; copy application-dev.yml.example (needs local Redis for unified auth)'
}
# Phase 4.2：可选 Nacos 单机注册发现（默认关闭；本地启用前先 docker compose up -d nacos 暴露 127.0.0.1:8848）
if (($env:AOLO_REGISTRY_NACOS_ENABLED -eq 'true' -or $env:AOLO_GATEWAY_DISCOVERY_ENABLED -eq 'true') -and -not (Test-Port 8848)) {
    Write-Host '[Nacos] WARN: Nacos registry/discovery enabled but 127.0.0.1:8848 not reachable (docker compose up -d nacos); gateway falls back to static AOLO_GATEWAY_*_URI'
}
# Phase 4.3：通知事件 RabbitMQ（dev 默认 redis-stream；若设 AOLO_NOTIFY_TRANSPORT=rabbitmq 需本机 5672 可达）
if ($env:AOLO_NOTIFY_TRANSPORT -eq 'rabbitmq' -and -not (Test-Port 5672)) {
    Write-Host '[RabbitMQ] WARN: AOLO_NOTIFY_TRANSPORT=rabbitmq but 127.0.0.1:5672 not reachable (docker compose up -d rabbitmq); trade outbox will retry until broker is up'
}
if (Test-Port 8081) {
    Write-Host '[Gateway] already running on 8081'
} else {
    if (Test-Path $gatewayJar) {
        Write-Host '[Gateway] starting jar...'
        Start-Process -FilePath $java -ArgumentList @('-jar', $gatewayJar) -WorkingDirectory (Join-Path $project 'aolo-backend') -WindowStyle Minimized
    } else {
        Write-Host "[Gateway] jar not found: $gatewayJar"
        Write-Host '[Gateway] run "mvn -q -DskipTests package" in aolo-backend first.'
    }
}

# 4. Frontends
$frontends = @(
    @{ Name = 'Web';      Dir = (Join-Path $project 'aolo-web');      Port = 5173 },
    @{ Name = 'Merchant'; Dir = (Join-Path $project 'aolo-merchant'); Port = 5174 },
    @{ Name = 'Platform'; Dir = (Join-Path $project 'aolo-platform'); Port = 5175 }
)

foreach ($fe in $frontends) {
    if (Test-Port $fe.Port) {
        Write-Host "[$($fe.Name)] already running on $($fe.Port)"
        continue
    }
    Write-Host "[$($fe.Name)] starting on $($fe.Port)..."
    if (Test-Path (Join-Path $fe.Dir 'node_modules')) {
        Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', "start `"Aolo $($fe.Name)`" /min cmd /k `"npm run dev`"" -WorkingDirectory $fe.Dir -WindowStyle Hidden
    } else {
        Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', "start `"Aolo $($fe.Name)`" /min cmd /k `"npm install --no-audit --no-fund && npm run dev`"" -WorkingDirectory $fe.Dir -WindowStyle Hidden
    }
}

# 5. Wait for all ports
Write-Host ''
Write-Host 'Waiting for services...'
$deadline = (Get-Date).AddSeconds(90)
$allUp = $false

do {
    Start-Sleep -Seconds 2
    $parts = @()
    $allUp = $true
    foreach ($item in @(
        @{ Name = 'MySQL';    Port = 3306 },
        @{ Name = 'Redis';    Port = 6379 },
        @{ Name = 'Account';  Port = 8084 },
        @{ Name = 'Product';  Port = 8085 },
        @{ Name = 'Trade';    Port = 8086 },
        @{ Name = 'Backend';  Port = 8082 },
        @{ Name = 'Notify';   Port = 8083 },
        @{ Name = 'Gateway';  Port = 8081 },
        @{ Name = 'Web';      Port = 5173 },
        @{ Name = 'Merchant'; Port = 5174 },
        @{ Name = 'Platform'; Port = 5175 }
    )) {
        $up = Test-Port $item.Port
        if (-not $up) { $allUp = $false }
        $parts += "$($item.Name)=$(if ($up) { 'UP' } else { 'WAIT' })"
    }
    Write-Host ($parts -join '  ')
} while (-not $allUp -and (Get-Date) -lt $deadline)

Write-Host ''
if ($allUp) {
    Write-Host 'All services are UP.'
} else {
    Write-Host 'Some services are still starting; check the minimized windows.'
}

Write-Host ''
Write-Host 'Buyer    http://localhost:5173'
Write-Host 'Merchant http://localhost:5174'
Write-Host 'Platform http://localhost:5175'
Write-Host 'Gateway  http://localhost:8081  (REST 统一入口)'
Write-Host 'Backend  http://localhost:8082'
Write-Host 'Notify   http://localhost:8083  (WS + 通知域 REST)'
Write-Host 'Account  http://localhost:8084  (账户域：登录/RBAC/商家店铺/平台账号)'
Write-Host 'Product  http://localhost:8085  (商品域：商品/类目/店铺/文件/库存)'
Write-Host 'Trade    http://localhost:8086  (交易/资金域：购物车/订单/支付/售后/资金/营销)'
Write-Host ''
Write-Host 'Accounts: buyer01/123456, merchant01/123456, admin/admin123'
Write-Host ''
if (-not $NoPause) {
    Write-Host 'Press Enter to close this window...'
    Read-Host | Out-Null
}
