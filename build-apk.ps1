param([Parameter(Mandatory)][string]$SdkPath,[Parameter(Mandatory)][string]$JdkPath)
$ErrorActionPreference = 'Stop'
$coffeeProject = $PSScriptRoot
$coffeeTargetApi = 37
$coffeeTools = Join-Path $SdkPath 'build-tools\36.0.0'
$coffeePlatform = Join-Path $SdkPath "platforms\android-${coffeeTargetApi}.0\android.jar"
if (!(Test-Path -LiteralPath $coffeePlatform -PathType Leaf)) {
    $coffeePlatform = Join-Path $SdkPath "platforms\android-$coffeeTargetApi\android.jar"
}
$coffeeMain = Join-Path $coffeeProject 'app\src\main'
$coffeeOut = Join-Path $coffeeProject 'build\cli'
$coffeeClasses = Join-Path $coffeeOut 'classes'
$coffeeGen = Join-Path $coffeeOut 'generated'
$coffeeDex = Join-Path $coffeeOut 'dex'
$coffeeKey = Join-Path $SdkPath 'coffee-demo-debug.jks'
$coffeeAapt = Join-Path $coffeeTools 'aapt2.exe'
$coffeeJava = Join-Path $JdkPath 'bin\java.exe'
$coffeeJavac = Join-Path $JdkPath 'bin\javac.exe'
$coffeeKeytool = Join-Path $JdkPath 'bin\keytool.exe'
function Invoke-CoffeeTool {
    param([string]$Executable, [string[]]$Arguments)
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$([IO.Path]::GetFileName($Executable)) returned $LASTEXITCODE" }
}
New-Item -ItemType Directory -Path $coffeeOut,$coffeeClasses,$coffeeGen,$coffeeDex -Force | Out-Null
$coffeeManifest = Join-Path $coffeeOut 'AndroidManifest.xml'
$coffeeManifestText = [IO.File]::ReadAllText((Join-Path $coffeeMain 'AndroidManifest.xml')).Replace('<manifest ', '<manifest package="ru.cupnear.demo" ')
[IO.File]::WriteAllText($coffeeManifest, $coffeeManifestText, [Text.UTF8Encoding]::new($false))

$coffeeResources = Join-Path $coffeeOut 'resources.zip'
$coffeeUnsigned = Join-Path $coffeeOut 'coffee-unsigned.apk'
$coffeeAligned = Join-Path $coffeeOut 'coffee-aligned.apk'
$coffeeOutput = Join-Path $coffeeOut 'coffee-nearby-demo.apk'
Invoke-CoffeeTool $coffeeAapt @('compile', '--dir', (Join-Path $coffeeMain 'res'), '-o', $coffeeResources)
Invoke-CoffeeTool $coffeeAapt @('link', '--manifest', $coffeeManifest, '-I', $coffeePlatform,
    '--java', $coffeeGen, '--min-sdk-version', '24',
    '--target-sdk-version', $coffeeTargetApi, '--version-code', '1', '--version-name', '1.0', '-o', $coffeeUnsigned, $coffeeResources)
$coffeeSources = @(Get-ChildItem -LiteralPath (Join-Path $coffeeMain 'java'),$coffeeGen -Recurse -File -Filter '*.java' | ForEach-Object FullName)
Invoke-CoffeeTool $coffeeJavac (@('-encoding', 'UTF-8', '--release', '8', '-classpath', $coffeePlatform,
    '-d', $coffeeClasses) + $coffeeSources)
$coffeeCompiled = @(Get-ChildItem -LiteralPath $coffeeClasses -Recurse -File -Filter '*.class' | ForEach-Object FullName)
Invoke-CoffeeTool $coffeeJava (@('-cp', (Join-Path $coffeeTools 'lib\d8.jar'), 'com.android.tools.r8.D8',
    '--lib', $coffeePlatform, '--min-api', '24', '--output', $coffeeDex) + $coffeeCompiled)

Add-Type -AssemblyName System.IO.Compression.FileSystem
$coffeeArchive = [IO.Compression.ZipFile]::Open($coffeeUnsigned, [IO.Compression.ZipArchiveMode]::Update)
try {
    $coffeeAssets = Join-Path $coffeeMain 'assets'
    Get-ChildItem -LiteralPath $coffeeAssets -Recurse -File | ForEach-Object {
        $assetName = 'assets/' + [IO.Path]::GetRelativePath($coffeeAssets, $_.FullName).Replace('\', '/')
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($coffeeArchive,
            $_.FullName, $assetName, [IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($coffeeArchive,
        (Join-Path $coffeeDex 'classes.dex'), 'classes.dex', [IO.Compression.CompressionLevel]::Optimal) | Out-Null
} finally {
    $coffeeArchive.Dispose()
}
Invoke-CoffeeTool (Join-Path $coffeeTools 'zipalign.exe') @('-f', '4', $coffeeUnsigned, $coffeeAligned)
if (!(Test-Path -LiteralPath $coffeeKey)) {
    Invoke-CoffeeTool $coffeeKeytool @('-genkeypair', '-noprompt', '-keystore', $coffeeKey,
        '-storepass', 'android', '-keypass', 'android', '-alias', 'coffeedemo', '-keyalg', 'RSA',
        '-keysize', '2048', '-validity', '3650', '-dname', 'CN=Coffee Demo Debug')
}
Invoke-CoffeeTool $coffeeJava @('-jar', (Join-Path $coffeeTools 'lib\apksigner.jar'),
    'sign', '--ks', $coffeeKey, '--ks-pass', 'pass:android', '--key-pass', 'pass:android',
    '--out', $coffeeOutput, $coffeeAligned)
Invoke-CoffeeTool $coffeeJava @('-jar', (Join-Path $coffeeTools 'lib\apksigner.jar'), 'verify', '--verbose', $coffeeOutput)
Invoke-CoffeeTool $coffeeAapt @('dump', 'badging', $coffeeOutput)
