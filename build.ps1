param([switch]$Verify)
$ErrorActionPreference = 'Stop'
$aliasDrive = $null
$projectPath = $PSScriptRoot
$localTools = Join-Path $projectPath '.tools'
if (!(Test-Path -LiteralPath (Join-Path $localTools 'gradle-8.9\bin\gradle.bat'))) {
    throw 'The local Gradle, JDK and Android SDK are required under .tools.'
}

# Use an ASCII path even when Gradle launches a worker through a legacy Windows codepage.
if ($projectPath -match '[^\x21-\x7e]') {
    $letter = 'YXWVUTSRQPONMLKJIHGFED'.ToCharArray() | Where-Object { !(Get-PSDrive -Name $_ -ErrorAction SilentlyContinue) } | Select-Object -First 1
    if (!$letter) { throw 'A temporary drive letter is required for the project path.' }
    $aliasDrive = "${letter}:"
    & subst.exe $aliasDrive $projectPath
    if ($LASTEXITCODE) { throw 'Could not alias the project directory.' }
    $projectPath = $aliasDrive + '\'
}
Push-Location -LiteralPath $projectPath
$variables = 'TEMP','TMP','TMPDIR','ANDROID_HOME','ANDROID_SDK_ROOT','ANDROID_USER_HOME','GRADLE_USER_HOME','JAVA_HOME','JAVA_TOOL_OPTIONS'
$prior = @{}
foreach ($variable in $variables) { $prior[$variable] = [Environment]::GetEnvironmentVariable($variable) }
try {
    $toolsPath = Join-Path $projectPath '.tools'
    $env:TEMP = Join-Path $toolsPath 'tmp'
    $env:TMP = $env:TEMP
    $env:TMPDIR = $env:TEMP
    $env:ANDROID_HOME = Join-Path $toolsPath 'sdk'
    $env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
    $env:ANDROID_USER_HOME = Join-Path $toolsPath 'android'
    $env:GRADLE_USER_HOME = Join-Path $toolsPath 'gradle-home'
    $env:JAVA_HOME = Join-Path $toolsPath 'jdk'
    $env:JAVA_TOOL_OPTIONS = "-Duser.home=$toolsPath\user -Djava.io.tmpdir=$env:TEMP -Dfile.encoding=UTF-8 -XX:-UsePerfData"
    $tasks = @(':app:assembleRelease')
    if ($Verify) {
        $tasks += ':app:testDebugUnitTest', ':app:lintDebug'
        $checks = Join-Path $toolsPath 'checks'
        $testSetup = Join-Path $checks 'ui.gradle'
        if (Test-Path -LiteralPath $testSetup) {
            # The loopback test uses a disposable TLS identity, separate from APK signing.
            $fixture = Join-Path $env:TEMP ([IO.Path]::GetRandomFileName())
            & (Join-Path $env:JAVA_HOME 'bin/keytool.exe') -genkeypair -alias fixture -keystore $fixture -storetype PKCS12 -storepass fixturetest -keyalg RSA -keysize 2048 -validity 2 -dname 'CN=localhost' -ext 'SAN=ip:127.0.0.1'
            if ($LASTEXITCODE) { throw 'Failed to prepare loopback HTTPS test.' }
            Move-Item -LiteralPath $fixture -Destination (Join-Path $checks 'localhost.p12') -Force
            $tasks += '-I', $testSetup
        }
    }
    & "$toolsPath\gradle-8.9\bin\gradle.bat" --no-daemon --console=plain @tasks
    if ($LASTEXITCODE) { throw 'Gradle build failed.' }

    $keysPath = Join-Path $toolsPath 'signing'
    $store = Join-Path $keysPath 'yimu.p12'
    $passFile = Join-Path $keysPath 'password.txt'
    if (!(Test-Path -LiteralPath $store)) {
        [IO.Directory]::CreateDirectory($keysPath) | Out-Null
        $bytes = New-Object byte[] 32
        $random = [Security.Cryptography.RandomNumberGenerator]::Create()
        $random.GetBytes($bytes)
        $random.Dispose()
        [IO.File]::WriteAllText($passFile, [Convert]::ToBase64String($bytes), [Text.Encoding]::ASCII)
        & "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -alias yimu -keystore $store -storetype PKCS12 -storepass:file $passFile -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Yimu Android'
        if ($LASTEXITCODE) { throw 'Failed to create the project signing key.' }
    }
    $release = Join-Path $projectPath 'app\build\outputs\apk\release'
    $metadata = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $release 'output-metadata.json') | ConvertFrom-Json
    $package = $metadata.elements[0]
    $unsigned = Join-Path $release $package.outputFile
    $signer = Join-Path $env:ANDROID_HOME 'build-tools\34.0.0\apksigner.bat'
    $staging = Join-Path $env:TEMP 'yimu-release.apk'
    & $signer sign --ks $store --ks-key-alias yimu --ks-pass "file:$passFile" --v4-signing-enabled false --out $staging $unsigned
    if ($LASTEXITCODE) { throw 'APK signing failed.' }
    & $signer verify --verbose $staging
    if ($LASTEXITCODE) { throw 'APK signature validation failed.' }
    $name = 'Yimu-' + $package.versionName + '.apk'
    Copy-Item -LiteralPath $staging -Destination (Join-Path $projectPath $name) -Force
    Write-Output (Join-Path $PSScriptRoot $name)
} finally {
    foreach ($variable in $variables) { [Environment]::SetEnvironmentVariable($variable, $prior[$variable]) }
    Pop-Location
    if ($aliasDrive) { & subst.exe $aliasDrive /d }
}
