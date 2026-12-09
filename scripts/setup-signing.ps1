$ErrorActionPreference = 'Stop'
$repository = 'Kyaw-Min-lwin/Prometheus'
$directory = Join-Path $env:LOCALAPPDATA 'Prometheus\Signing'
$keyFile = Join-Path $directory 'prometheus.p12'
$keytool = Get-Command keytool.exe -ErrorAction SilentlyContinue
if (!$keytool -and $env:JAVA_HOME) {
    $keytool = Get-Command (Join-Path $env:JAVA_HOME 'bin\keytool.exe') -ErrorAction SilentlyContinue
}
$keytoolPath = $keytool.Source
if (!$keytoolPath) {
    $keytoolPath = Get-ChildItem (Join-Path $env:ProgramFiles 'Java\jdk*\bin\keytool.exe') `
        -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
}
if (!$keytoolPath) { throw 'Add the JDK bin folder to PATH and run this script again.' }

gh auth status
if ($LASTEXITCODE -ne 0) { throw 'Run gh auth login in PowerShell, then rerun this script.' }

New-Item -ItemType Directory -Path $directory -Force | Out-Null
$password = Read-Host 'Enter a signing password you have saved securely (at least 12 characters)' -AsSecureString
$buffer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($password)
try {
    $env:PROMETHEUS_LOCAL_SIGNING_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($buffer)
    if ($env:PROMETHEUS_LOCAL_SIGNING_PASSWORD.Length -lt 12) {
        throw 'The signing password needs at least 12 characters.'
    }
    if (!(Test-Path -LiteralPath $keyFile)) {
        & $keytoolPath -genkeypair -alias prometheus -keystore $keyFile -storetype PKCS12 `
            -storepass:env PROMETHEUS_LOCAL_SIGNING_PASSWORD -keyalg RSA -keysize 3072 `
            -validity 10000 -dname 'CN=Prometheus'
        if ($LASTEXITCODE -ne 0) { throw 'Key generation failed.' }
    }
    & $keytoolPath -list -alias prometheus -keystore $keyFile -storetype PKCS12 `
        -storepass:env PROMETHEUS_LOCAL_SIGNING_PASSWORD | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'The key could not be opened with that password.' }

    [Convert]::ToBase64String([IO.File]::ReadAllBytes($keyFile)) | gh secret set PROMETHEUS_KEYSTORE --repo $repository
    if ($LASTEXITCODE -ne 0) { throw 'GitHub refused the keystore secret.' }
    $env:PROMETHEUS_LOCAL_SIGNING_PASSWORD | gh secret set PROMETHEUS_KEYSTORE_PASSWORD --repo $repository
    if ($LASTEXITCODE -ne 0) { throw 'GitHub refused the signing password secret.' }
    gh workflow run stage-0-apk.yml --repo $repository --ref main
    if ($LASTEXITCODE -ne 0) { throw 'Secrets were saved. Start the build manually from GitHub Actions.' }
    Write-Output "Signing configured. Back up $keyFile and keep its password separately."
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($buffer)
    Remove-Item Env:PROMETHEUS_LOCAL_SIGNING_PASSWORD -ErrorAction SilentlyContinue
}
