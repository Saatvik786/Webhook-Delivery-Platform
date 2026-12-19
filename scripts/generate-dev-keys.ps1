$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$secrets = Join-Path $root "secrets"
New-Item -ItemType Directory -Force -Path $secrets | Out-Null
$openssl = Get-Command openssl -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
if (-not $openssl) {
  $gitOpenSsl = "C:\Program Files\Git\usr\bin\openssl.exe"
  if (Test-Path $gitOpenSsl) { $openssl = $gitOpenSsl }
}
if (-not $openssl) { throw "openssl not found. Install Git for Windows or OpenSSL and retry." }
$private = Join-Path $secrets "jwt-private.pem"
$public = Join-Path $secrets "jwt-public.pem"
if (-not (Test-Path $private)) {
  & $openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out $private
  & $openssl rsa -in $private -pubout -out $public
  Write-Host "Wrote $private and $public"
} else {
  Write-Host "Keys already exist in $secrets"
}
$kekFile = Join-Path $secrets "endpoint-kek.txt"
if (-not (Test-Path $kekFile)) {
  $kek = [Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 } | ForEach-Object { [byte]$_ }))
  Set-Content -NoNewline -Path $kekFile -Value $kek
  Write-Host "Wrote $kekFile"
}
Write-Host "Set AUTH_JWT_PRIVATE_KEY_PATH and AUTH_JWT_PUBLIC_KEY_PATH to these files (Compose mounts ./secrets)."
