param(
  [string]$Gateway = "http://localhost:8080",
  [string]$Mailhog = "http://localhost:8025"
)

$ErrorActionPreference = "Stop"
$slug = "e2e-" + [guid]::NewGuid().ToString("N").Substring(0, 8)
$email = "ops@$slug.test"
$password = "password1"
$headers = @{ "Content-Type" = "application/json"; "X-Correlation-Id" = [guid]::NewGuid().ToString() }

function Invoke-Json($method, $url, $body, $token, $idempotencyKey) {
  $h = @{ "Content-Type" = "application/json"; "X-Correlation-Id" = [guid]::NewGuid().ToString() }
  if ($token) { $h["Authorization"] = "Bearer $token" }
  if ($idempotencyKey) { $h["Idempotency-Key"] = $idempotencyKey }
  try {
    if ($body) {
      return Invoke-RestMethod -Method $method -Uri $url -Headers $h -Body $body
    }
    return Invoke-RestMethod -Method $method -Uri $url -Headers $h
  } catch {
    $resp = $_.Exception.Response
    if ($resp) {
      $reader = New-Object System.IO.StreamReader($resp.GetResponseStream())
      Write-Host "HTTP $($resp.StatusCode.value__) $url $($reader.ReadToEnd())"
    }
    throw
  }
}

Write-Host "1. Register $slug"
$tokens = Invoke-Json POST "$Gateway/api/v1/auth/register" (@{
  tenantName = "E2E $slug"; tenantSlug = $slug; email = $email; password = $password
} | ConvertTo-Json -Depth 6)
$token = $tokens.accessToken

Write-Host "2. Create endpoint"
$endpoint = Invoke-Json POST "$Gateway/api/v1/endpoints" (@{
  url = "https://httpbin.org/status/500"
  description = "e2e exhausted"
  timeoutMs = 5000
  maxRetries = 1
  eventTypes = @("order.created")
} | ConvertTo-Json -Depth 6) $token

Write-Host "3. Publish event"
$event = Invoke-Json POST "$Gateway/api/v1/events" (@{
  eventType = "order.created"
  payload = @{ orderId = "e2e-1" }
  source = "e2e"
} | ConvertTo-Json -Depth 6) $token ([guid]::NewGuid().ToString())

Write-Host "4. Poll delivery status"
$deadline = (Get-Date).AddMinutes(2)
$detail = $null
do {
  Start-Sleep -Seconds 2
  $detail = Invoke-Json GET "$Gateway/api/v1/events/$($event.id)" $null $token
  $status = $detail.deliveries[0].status
  Write-Host "   status=$status"
} while ($status -notin @("EXHAUSTED", "SUCCESS") -and (Get-Date) -lt $deadline)

if (-not $detail.deliveries) { throw "No delivery projection yet" }

Write-Host "5. Analytics"
$overview = $null
$analyticsDeadline = (Get-Date).AddSeconds(45)
do {
  Start-Sleep -Seconds 2
  $overview = Invoke-Json GET "$Gateway/api/v1/analytics/overview" $null $token
  Write-Host "   success=$($overview.successCount) failed=$($overview.failedCount) exhausted=$($overview.exhaustedCount)"
} while ($overview.exhaustedCount -lt 1 -and (Get-Date) -lt $analyticsDeadline)
if ($overview.exhaustedCount -lt 1) { throw "Analytics did not ingest the exhausted fact" }

Write-Host "6. Mailhog (exhausted email)"
try {
  $messages = Invoke-RestMethod -Uri "$Mailhog/api/v2/messages"
  Write-Host "   mailhog count=$($messages.total)"
} catch {
  Write-Host "   mailhog not reachable (optional)"
}

Write-Host "E2E finished for tenant $slug event $($event.id)"
