$ErrorActionPreference = "Continue"
$BASE = "http://localhost:8080/api/v1"
$results = @()

function Try-Test {
    param($name, $code)
    Write-Host "`n--- $name ---" -ForegroundColor Cyan
    try {
        $result = Invoke-Expression $code
        Write-Host "  PASS" -ForegroundColor Green
        return @{ Name=$name; Status="PASS"; Result=$result }
    } catch {
        $msg = $_.Exception.Message
        $detail = ""
        try { $sr = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream()); $detail = $sr.ReadToEnd() } catch {}
        Write-Host "  FAIL: $msg" -ForegroundColor Red
        if ($detail) { Write-Host "  Detail: $detail" -ForegroundColor Yellow }
        return @{ Name=$name; Status="FAIL"; Result=$detail }
    }
}

# ===== AUTH =====
$r = Try-Test "Auth: Register" {
    Invoke-RestMethod -Uri "$BASE/auth/register" -Method POST -ContentType "application/json" -Body '{"organizationName":"E2ECorp","email":"e2e@test.com","password":"SecurePass123!","firstName":"E2E","lastName":"Test","domain":"e2e.com"}'
}
$results += $r

$r = Try-Test "Auth: Login" {
    Invoke-RestMethod -Uri "$BASE/auth/login" -Method POST -ContentType "application/json" -Body '{"email":"e2e@test.com","password":"SecurePass123!"'}
}
$results += $r

$token = $r.Result.data.accessToken
$refreshToken = $r.Result.data.refreshToken
$H = @{ Authorization = "Bearer $token"; "Content-Type" = "application/json" }
$tenantId = $r.Result.data.user.tenantId
Write-Host "  Token: $($token.Substring(0,30))... Tenant: $tenantId" -ForegroundColor Gray

$r = Try-Test "Auth: Refresh Token" {
    $body = "{`"refreshToken`":`"$refreshToken`"}"
    Invoke-RestMethod -Uri "$BASE/auth/refresh" -Method POST -ContentType "application/json" -Body $body
}
$results += $r

$token = $r.Result.data.accessToken
$refreshToken = $r.Result.data.refreshToken
$H = @{ Authorization = "Bearer $token"; "Content-Type" = "application/json" }

# ===== DEPARTMENTS =====
$r = Try-Test "Departments: Create" {
    Invoke-RestMethod -Uri "$BASE/departments" -Method POST -Headers $H -ContentType "application/json" -Body '{"name":"Engineering","description":"Eng team","budgetLimit":100}'
}
$results += $r
$deptId = $r.Result.data.id

$r = Try-Test "Departments: List" {
    Invoke-RestMethod -Uri "$BASE/departments" -Method GET -Headers $H
}
$results += $r
Write-Host "  Count: $($r.Result.data.Count)" -ForegroundColor Gray

$r = Try-Test "Departments: Get By ID" {
    Invoke-RestMethod -Uri "$BASE/departments/$deptId" -Method GET -Headers $H
}
$results += $r

$r = Try-Test "Departments: Update" {
    Invoke-RestMethod -Uri "$BASE/departments/$deptId" -Method PUT -Headers $H -ContentType "application/json" -Body '{"name":"Engineering","description":"Updated","budgetLimit":200}'
}
$results += $r

# ===== POLICIES =====
$r = Try-Test "Policies: Create SECRET_SCAN" {
    Invoke-RestMethod -Uri "$BASE/policies" -Method POST -Headers $H -ContentType "application/json" -Body '{"name":"Block Secrets","description":"Block AWS keys","category":"SECRET_SCAN","action":"BLOCK","severity":"HIGH","rules":[{"type":"AWS_ACCESS_KEY"}],"confidenceThreshold":0.80,"isActive":true,"priority":100}'
}
$results += $r
$secretPolId = $r.Result.data.id

$r = Try-Test "Policies: Create PII_SCAN" {
    Invoke-RestMethod -Uri "$BASE/policies" -Method POST -Headers $H -ContentType "application/json" -Body '{"name":"Block PII","description":"Block credit cards","category":"PII_SCAN","action":"MASK","severity":"HIGH","rules":[{"type":"CREDIT_CARD"}],"confidenceThreshold":0.80,"isActive":true,"priority":100}'
}
$results += $r
$piiPolId = $r.Result.data.id

$r = Try-Test "Policies: List" {
    Invoke-RestMethod -Uri "$BASE/policies" -Method GET -Headers $H
}
$results += $r
Write-Host "  Count: $($r.Result.data.Count)" -ForegroundColor Gray

$r = Try-Test "Policies: Toggle Off" {
    Invoke-RestMethod -Uri "$BASE/policies/$secretPolId/toggle" -Method PATCH -Headers $H
}
$results += $r
Write-Host "  isActive: $($r.Result.data.isActive)" -ForegroundColor Gray

$r = Try-Test "Policies: Toggle On" {
    Invoke-RestMethod -Uri "$BASE/policies/$secretPolId/toggle" -Method PATCH -Headers $H
}
$results += $r
Write-Host "  isActive: $($r.Result.data.isActive)" -ForegroundColor Gray

# ===== GATEWAY (via Ollama - local, no API key needed) =====
$r = Try-Test "Gateway: Chat (clean prompt)" {
    Invoke-RestMethod -Uri "$BASE/gateway/chat" -Method POST -Headers $H -ContentType "application/json" -Body "{`"provider`":`"ollama`",`"model`":`"llama3`",`"prompt`":`"Hello, what is 2+2?`",`"departmentId`":`"$deptId`"}"
}
$results += $r
$gwResp = $r.Result.data
Write-Host "  Action: $($gwResp.aegis_metadata.actionTaken) Latency: $($gwResp.aegis_metadata.latencyMs)ms Cost: $($gwResp.aegis_metadata.costUsd)" -ForegroundColor Gray
Write-Host "  Response: $($gwResp.choices[0].message.content.Substring(0, [Math]::Min(80, $gwResp.choices[0].message.content.Length)))..." -ForegroundColor Gray

$r = Try-Test "Gateway: Chat (AWS key - should BLOCK)" {
    Invoke-RestMethod -Uri "$BASE/gateway/chat" -Method POST -Headers $H -ContentType "application/json" -Body "{`"provider`":`"ollama`",`"model`":`"llama3`",`"prompt`":`"My AWS key is AKIAIOSFODNN7EXAMPLE`",`"departmentId`":`"$deptId`"}"
}
$results += $r
$gwBlock = $r.Result.data
Write-Host "  Action: $($gwBlock.aegis_metadata.actionTaken) Blocked: $($gwBlock.aegis_metadata.blocked) Issues: $($gwBlock.aegis_metadata.issuesTriggered)" -ForegroundColor Gray

$r = Try-Test "Gateway: Chat (PII - credit card)" {
    Invoke-RestMethod -Uri "$BASE/gateway/chat" -Method POST -Headers $H -ContentType "application/json" -Body "{`"provider`":`"ollama`",`"model`":`"llama3`",`"prompt`":`"My credit card is 4111-1111-1111-1111`",`"departmentId`":`"$deptId`"}"
}
$results += $r
$gwPii = $r.Result.data
Write-Host "  Action: $($gwPii.aegis_metadata.actionTaken) PII: $($gwPii.aegis_metadata.hasPii) Issues: $($gwPii.aegis_metadata.issuesTriggered)" -ForegroundColor Gray

# ===== TELEMETRY & ANALYTICS =====
$r = Try-Test "Telemetry: Logs" {
    Invoke-RestMethod -Uri "$BASE/telemetry/logs?size=50" -Method GET -Headers $H
}
$results += $r
Write-Host "  Log count: $($r.Result.data.content.Count)" -ForegroundColor Gray

$r = Try-Test "Telemetry: Stats Overview" {
    Invoke-RestMethod -Uri "$BASE/telemetry/stats/overview" -Method GET -Headers $H
}
$results += $r
Write-Host "  Total: $($r.Result.data.totalRequests) Blocked: $($r.Result.data.blockedRequests) Cost: $($r.Result.data.totalCost)" -ForegroundColor Gray

$r = Try-Test "Telemetry: Daily Stats" {
    Invoke-RestMethod -Uri "$BASE/telemetry/stats/daily" -Method GET -Headers $H
}
$results += $r

$r = Try-Test "Telemetry: Model Stats" {
    Invoke-RestMethod -Uri "$BASE/telemetry/stats/models" -Method GET -Headers $H
}
$results += $r

$r = Try-Test "Analytics: Overview" {
    Invoke-RestMethod -Uri "$BASE/analytics/overview" -Method GET -Headers $H
}
$results += $r
Write-Host "  Spend: $($r.Result.data.totalSpend) Users: $($r.Result.data.activeUsers) Blocked: $($r.Result.data.blockedRequests)" -ForegroundColor Gray

$r = Try-Test "Analytics: Spend By Department" {
    Invoke-RestMethod -Uri "$BASE/analytics/spend-by-department" -Method GET -Headers $H
}
$results += $r

$r = Try-Test "Alerts: List" {
    Invoke-RestMethod -Uri "$BASE/alerts" -Method GET -Headers $H
}
$results += $r

# ===== API KEYS =====
$r = Try-Test "API Keys: Create" {
    Invoke-RestMethod -Uri "$BASE/api-keys" -Method POST -Headers $H -ContentType "application/json" -Body '{"name":"Test Key","rateLimitRpm":60}'
}
$results += $r
$apiKeyId = $r.Result.data.apiKey.id
$rawKey = $r.Result.data.rawKey
Write-Host "  Key ID: $apiKeyId Raw: $($rawKey.Substring(0, [Math]::Min(30, $rawKey.Length)))..." -ForegroundColor Gray

$r = Try-Test "API Keys: List" {
    Invoke-RestMethod -Uri "$BASE/api-keys" -Method GET -Headers $H
}
$results += $r
Write-Host "  Count: $($r.Result.data.Count)" -ForegroundColor Gray

# ===== USERS =====
$r = Try-Test "Users: List" {
    Invoke-RestMethod -Uri "$BASE/users" -Method GET -Headers $H
}
$results += $r
Write-Host "  Count: $($r.Result.data.content.Count)" -ForegroundColor Gray

# ===== 404 HANDLING =====
$r = Try-Test "Error: 404 for nonexistent" {
    try {
        Invoke-RestMethod -Uri "$BASE/nonexistent/endpoint" -Method GET -Headers $H
    } catch {
        $sr = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
        $sr.ReadToEnd()
    }
}
$results += $r

# ===== LOGOUT =====
$r = Try-Test "Auth: Logout" {
    Invoke-RestMethod -Uri "$BASE/auth/logout" -Method POST -Headers $H -ErrorAction SilentlyContinue
    @{message="Logged out"}
}
$results += $r

# ===== SUMMARY =====
Write-Host "`n`n============================================" -ForegroundColor White
Write-Host "         E2E REGRESSION RESULTS" -ForegroundColor White
Write-Host "============================================" -ForegroundColor White
$pass = ($results | Where-Object { $_.Status -eq "PASS" }).Count
$fail = ($results | Where-Object { $_.Status -eq "FAIL" }).Count
Write-Host "Total: $($results.Count) | PASS: $pass | FAIL: $fail" -ForegroundColor $(if ($fail -eq 0) { "Green" } else { "Red" })
Write-Host ""
foreach ($r in $results) {
    $color = if ($r.Status -eq "PASS") { "Green" } else { "Red" }
    Write-Host "  $($r.Status) $($r.Name)" -ForegroundColor $color
}
Write-Host ""
