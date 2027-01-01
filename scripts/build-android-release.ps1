# Build a signed internal-testing candidate. Never uploads or publishes it.
[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][ValidateRange(0,2099999999)][int]$PreviousVersionCode,
    [Parameter(Mandatory=$true)][ValidateRange(1,2100000000)][int]$VersionCode,
    [Parameter(Mandatory=$true)][ValidatePattern('^(?:[0-9A-Fa-f]{2}:){19}[0-9A-Fa-f]{2}$|^[0-9A-Fa-f]{40}$')][string]$ExpectedUploadSha1,
    [string]$VersionName = '2.0.0',
    [string]$KeystorePath = 'F:\App\Jaanify-Play-Signing\jaanify-upload.jks',
    [string]$KeyAlias = 'jaanify-upload',
    [switch]$VerifyOnly
)
$ErrorActionPreference = 'Stop'
if ($VersionCode -le $PreviousVersionCode) { throw 'New version code must exceed the highest code in Play Console.' }
if (-not (Test-Path -LiteralPath $KeystorePath -PathType Leaf)) { throw 'Original upload keystore not found. Do not create a replacement.' }
$root = Split-Path -Parent $PSScriptRoot
$configPath = Join-Path $root 'app\google-services.json'
if (-not (Test-Path -LiteralPath $configPath -PathType Leaf)) { throw 'Download the jaanify-prod Google services file to app\google-services.json.' }
$config = Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json
if ($config.project_info.project_id -ne 'jaanify-prod') { throw 'Wrong Firebase project. Release requires jaanify-prod.' }
if (-not ($config.client.client_info.android_client_info.package_name -contains 'com.jaanify.app')) { throw 'Wrong Firebase Android package.' }
$names = @('ANDROID_KEYSTORE_PATH','ANDROID_KEYSTORE_PASSWORD','ANDROID_KEY_ALIAS','ANDROID_KEY_PASSWORD')
$old = @{}
foreach ($name in $names) { $old[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }
function Read-PrivatePassword([string]$Prompt) {
    $secret = Read-Host $Prompt -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr); $secret.Dispose() }
}
Push-Location $root
try {
    $env:ANDROID_KEYSTORE_PATH = (Resolve-Path -LiteralPath $KeystorePath).Path
    $env:ANDROID_KEY_ALIAS = $KeyAlias
    $env:ANDROID_KEYSTORE_PASSWORD = Read-PrivatePassword 'Original upload keystore password'
    $env:ANDROID_KEY_PASSWORD = Read-PrivatePassword 'Upload private key password'
    if ([string]::IsNullOrWhiteSpace($env:ANDROID_KEYSTORE_PASSWORD) -or
        [string]::IsNullOrWhiteSpace($env:ANDROID_KEY_PASSWORD)) { throw 'Both signing passwords are required.' }
    $releaseArgs = @("-PjaanifyVersionCode=$VersionCode", "-PjaanifyPreviousVersionCode=$PreviousVersionCode", "-PjaanifyVersionName=$VersionName", "-PjaanifyExpectedUploadSha1=$ExpectedUploadSha1")
    & .\gradlew.bat --no-daemon :app:verifyReleaseInputs @releaseArgs
    if ($LASTEXITCODE -ne 0) { throw "Release preflight failed ($LASTEXITCODE). Check the original upload key, passwords, Firebase config and Play version. No build or upload performed." }
    if ($VerifyOnly) {
        Write-Host "Release preflight passed. No bundle built or uploaded."
        return
    }
    & .\gradlew.bat --no-daemon :shared:testDebugUnitTest :app:testDebugUnitTest :app:bundleRelease @releaseArgs
    if ($LASTEXITCODE -ne 0) { throw "Gradle tests or release build failed ($LASTEXITCODE). No upload performed." }
    $bundle = Get-Item -LiteralPath 'app\build\outputs\bundle\release\app-release.aab'
    # Inspect the actual bundle certificate, not just the configured keystore.
    $keytool = if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\keytool.exe'))) {
        Join-Path $env:JAVA_HOME 'bin\keytool.exe'
    } else {
        (Get-Command keytool -CommandType Application -ErrorAction Stop).Source
    }
    $certificateOutput = & $keytool '-J-Duser.language=en' '-J-Duser.country=US' -printcert -jarfile $bundle.FullName 2>&1
    if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the built AAB signing certificate. Do not upload it.' }
    $fingerprints = @([regex]::Matches(($certificateOutput -join "`n"), '(?im)^\s*SHA-?1\s*:\s*((?:[0-9a-f]{2}:){19}[0-9a-f]{2})\s*
    Get-FileHash -LiteralPath $bundle.FullName -Algorithm SHA256 | Format-List
    Write-Host 'Do not publish publicly until all release gates pass. No upload was performed.'
}
finally {
    foreach ($name in $names) { [Environment]::SetEnvironmentVariable($name, $old[$name], 'Process') }
    Pop-Location
}
) | ForEach-Object { $_.Groups[1].Value.Replace(':','').ToUpperInvariant() } | Select-Object -Unique)
    $expected = $ExpectedUploadSha1.Replace(':','').ToUpperInvariant()
    if ($fingerprints.Count -ne 1 -or $fingerprints[0] -ne $expected) {
        throw "Built AAB certificate does not match the expected upload key. Found: $($fingerprints -join ', '). Do not upload; clean and rebuild."
    }
    Write-Host "VERIFIED BUNDLE CERTIFICATE SHA-1: $ExpectedUploadSha1"
    Write-Host "SIGNED CANDIDATE: $($bundle.FullName)"
    Get-FileHash -LiteralPath $bundle.FullName -Algorithm SHA256 | Format-List
    Write-Host 'Do not publish publicly until all release gates pass. No upload was performed.'
}
finally {
    foreach ($name in $names) { [Environment]::SetEnvironmentVariable($name, $old[$name], 'Process') }
    Pop-Location
}
