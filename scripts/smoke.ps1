# Template smoke: health, login, product UTC, order lifecycle, cancel restore.
$ErrorActionPreference = "Stop"
$Base = if ($env:INSTANCESCALE_BASE_URL) { $env:INSTANCESCALE_BASE_URL } else { "http://localhost:8080" }

function Invoke-Json($Method, $Url, $Body, $Token) {
    $headers = @{ "Content-Type" = "application/json" }
    if ($Token) { $headers["Authorization"] = "Bearer $Token" }
    if ($Body) {
        return Invoke-RestMethod -Method $Method -Uri $Url -Headers $headers -Body $Body
    }
    return Invoke-RestMethod -Method $Method -Uri $Url -Headers $headers
}

$health = Invoke-Json GET "$Base/actuator/health"
if ($health.status -ne "UP") { throw "health is $($health.status)" }
if ($health.components.rocketMq.status -ne "UP") { throw "rocketMq health is $($health.components.rocketMq.status)" }
if ($health.components.localMessage.status -ne "UP") { throw "localMessage health is $($health.components.localMessage.status)" }
if ($health.components.minio.status -ne "UP") { throw "minio health is $($health.components.minio.status)" }

$unauth = curl.exe -sS -o NUL -w "%{http_code}" -X POST "$Base/api/order/create" -H "Content-Type: application/json" --data "{}"
if ($unauth -ne "401") { throw "unauthenticated invalid order body should be 401, got $unauth" }

$login = Invoke-Json POST "$Base/api/user/login" '{"phone":"13800000001","password":"Demo@123456"}'
$token = $login.data.token
if (-not $token) { throw "login failed" }

$pageZero = curl.exe -sS -o NUL -w "%{http_code}" "$Base/api/product/list?currentPage=1&pageSize=0"
if ($pageZero -ne "400") { throw "pageSize 0 should be 400, got $pageZero" }
$badId = curl.exe -sS -o NUL -w "%{http_code}" "$Base/api/product/get?id=0"
if ($badId -ne "400") { throw "product id 0 should be 400, got $badId" }
$badCreate = curl.exe -sS -o NUL -w "%{http_code}" -X POST "$Base/api/order/create" -H "Content-Type: application/json" -H "Authorization: Bearer $token" --data '{"productId":0,"quantity":1,"address":"smoke"}'
if ($badCreate -ne "400") { throw "order productId 0 should be 400, got $badCreate" }
$longName = curl.exe -sS -o NUL -w "%{http_code}" "$Base/api/product/list?productName=$('n' * 257)"
if ($longName -ne "400") { throw "overlong productName should be 400, got $longName" }
$prom = curl.exe -sS -o NUL -w "%{http_code}" "$Base/actuator/prometheus"
if ($prom -ne "200") { throw "local prometheus scrape failed: $prom" }

$product = Invoke-Json GET "$Base/api/product/get?id=1"
if ($product.code -ne "OK") { throw "product get failed" }
if ($product.data.createTime -notmatch "Z$") { throw "product createTime is not UTC: $($product.data.createTime)" }

$stockBefore = [int]$product.data.stock
$created = Invoke-Json POST "$Base/api/order/create" '{"productId":1,"quantity":1,"address":"smoke"}' $token
$orderId = $created.data
if (-not $orderId) { throw "order create failed" }

$order = Invoke-Json GET "$Base/api/order/get?id=$orderId" $null $token
if ($order.data.createTime -notmatch "Z$") { throw "createTime is not UTC: $($order.data.createTime)" }

$afterCreate = Invoke-Json GET "$Base/api/product/get?id=1"
if ($afterCreate.data.modifyTime -notmatch "Z$") { throw "product modifyTime is not UTC: $($afterCreate.data.modifyTime)" }
$modifyAt = [datetimeoffset]::Parse($afterCreate.data.modifyTime)
if ([math]::Abs(($modifyAt.UtcDateTime - [datetime]::UtcNow).TotalMinutes) -gt 10) {
    throw "product modifyTime is not near UTC now: $($afterCreate.data.modifyTime)"
}

Invoke-Json POST "$Base/api/order/cancel?id=$orderId" $null $token | Out-Null
$restored = Invoke-Json GET "$Base/api/product/get?id=1"
if ([int]$restored.data.stock -ne $stockBefore) { throw "cancel did not restore stock" }

Start-Sleep -Seconds 4
$created2 = Invoke-Json POST "$Base/api/order/create" '{"productId":1,"quantity":1,"address":"smoke-pay"}' $token
$orderId2 = $created2.data
Invoke-Json POST "$Base/api/order/pay?id=$orderId2" $null $token | Out-Null
Invoke-Json POST "$Base/api/order/ship?id=$orderId2" $null $token | Out-Null
Invoke-Json POST "$Base/api/order/complete?id=$orderId2" $null $token | Out-Null
$done = Invoke-Json GET "$Base/api/order/get?id=$orderId2" $null $token
if ($done.data.status -ne 4) { throw "order did not complete" }

$peer = Invoke-Json GET "$Base/api/user/peer" $null $token
if ($peer.code -ne "OK") { throw "feign peer failed" }
$me = Invoke-Json GET "$Base/api/user/me" $null $token
Invoke-Json POST "$Base/api/user/update" ("{`"id`":$($me.data.id),`"bio`":`"smoke`"}") $token | Out-Null
Start-Sleep -Seconds 4
$logs = Invoke-Json GET "$Base/api/user/logs" $null $token
if (-not $logs.data -or $logs.data.Count -lt 1) { throw "user logs empty" }
if ($logs.data[0].createTime -notmatch "Z$") { throw "user log createTime is not UTC" }
$uploadFile = Join-Path $env:TEMP "instancescale-upload.txt"
Set-Content -Path $uploadFile -Value "instancescale-upload" -Encoding ascii
$upload = curl.exe -sS -X POST "$Base/api/file/upload" -H "Authorization: Bearer $token" -F "file=@$uploadFile"
if ($upload -notmatch '"code"\s*:\s*"OK"') { throw "file upload failed: $upload" }
$mismatch = curl.exe -sS -o NUL -w "%{http_code}" -X POST "$Base/api/file/upload" -H "Authorization: Bearer $token" -F "file=@$uploadFile;type=application/javascript"
if ($mismatch -ne "400") { throw "mismatched upload type should be 400, got $mismatch" }
$uploadUrl = ($upload | ConvertFrom-Json).data.url
$anonCode = curl.exe -sS -o NUL -w "%{http_code}" $uploadUrl
if ($anonCode -eq "200") { throw "minio object is publicly readable" }
$encoded = [uri]::EscapeDataString($uploadUrl)
$downloadCode = curl.exe -sS -o NUL -w "%{http_code}" "$Base/api/file/download?url=$encoded" -H "Authorization: Bearer $token"
if ($downloadCode -ne "200") { throw "file download failed: $downloadCode" }
Invoke-Json POST "$Base/api/user/logout" $null $token | Out-Null
$afterLogout = curl.exe -sS -o NUL -w "%{http_code}" "$Base/api/user/me" -H "Authorization: Bearer $token"
if ($afterLogout -ne "401") { throw "logout did not revoke token" }

Write-Host "SMOKE OK orderId=$orderId2 createTime=$($order.data.createTime)"
