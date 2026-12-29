param(
    [string]$Ndk = "D:/apps/AndroidNDK/android-ndk-r26d",
    [string]$Sdk = 'D:/apps/AndroidSDK',
    [string]$Gradle = 'D:/apps/gradle-9.7.1/bin/gradle.bat',
    [string]$GradleCache = 'D:/apps/GradleCache',
    [switch]$Offline,
    [string]$XposedApi = "$env:TEMP/hb102.aar"
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
function Invoke-Checked([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program exited with $LASTEXITCODE" }
}

$platform = Join-Path $Sdk 'platforms/android-36/android.jar'
$tools = Join-Path $Sdk 'build-tools/37.0.0'
$build = Join-Path $PSScriptRoot 'build'
$stubs = Join-Path $build 'stubs'
$apk = Join-Path $build 'HyperBack-5.0.13.apk'
New-Item -ItemType Directory -Force $build,$stubs | Out-Null
if (!(Test-Path -LiteralPath $XposedApi)) {
    Invoke-Checked 'curl.exe' @('-fLsS','https://repo.maven.apache.org/maven2/io/github/libxposed/api/102.0.0/api-102.0.0.aar','-o',$XposedApi)
}
if ((Get-FileHash -LiteralPath $XposedApi).Hash -ne '423484A6E1807E7A423C4B88FCD8176D104318259D91791877FED88FE91479D0') { throw 'Unexpected libxposed API artifact' }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($XposedApi)
try {
    $apiJar = Join-Path $build 'api-102.jar'
    [IO.Compression.ZipFileExtensions]::ExtractToFile($archive.GetEntry('classes.jar'),$apiJar,$true)
} finally { $archive.Dispose() }
$stubSources = @(Get-ChildItem "$PSScriptRoot/stubs" -Recurse -Filter '*.java' | ForEach-Object FullName)
Invoke-Checked 'javac' (@('--release','17','-cp',$platform,'-d',$stubs) + $stubSources)
Invoke-Checked 'jar' @('cf',"$build/platform-stubs.jar",'-C',$stubs,'.')
Invoke-Checked "$Ndk/ndk-build.cmd" @('-j4','NDK_PROJECT_PATH=null','APP_BUILD_SCRIPT=third-party/hyperceiler/os4/Android.mk','APP_ABI=arm64-v8a','APP_PLATFORM=android-34','APP_STL=c++_static','NDK_OUT=build/home413/obj','NDK_LIBS_OUT=build/home413/libs')
$env:ANDROID_HOME = $Sdk
$env:GRADLE_USER_HOME = $GradleCache
$gradleArgs = @('-p',$PSScriptRoot,':assembleRelease')
if ($Offline) { $gradleArgs += '--offline' }
Invoke-Checked $Gradle $gradleArgs
$gradleApk = @(Get-ChildItem "$build/outputs/apk/release" -Filter '*-release-unsigned.apk')
if ($gradleApk.Count -ne 1) { throw 'Expected one unsigned release APK' }
Copy-Item -LiteralPath $gradleApk[0].FullName -Destination "$build/unsigned.apk" -Force
Push-Location $PSScriptRoot
try { Invoke-Checked 'jar' @('uf',"$build/unsigned.apk",'META-INF/xposed','NOTICE.txt','third-party/mmgg/LICENSE','third-party/hyperceiler/LICENSE','-C','third-party/backdrop','LICENSE') }
finally { Pop-Location }
Invoke-Checked "$tools/zipalign.exe" @('-f','-P','16','4',"$build/unsigned.apk","$build/aligned.apk")
$key = Join-Path $build 'test-signing.jks'
if (!(Test-Path -LiteralPath $key)) {
    Invoke-Checked 'keytool' @('-genkeypair','-keystore',$key,'-storepass','android','-keypass','android','-alias','hyperback','-keyalg','RSA','-keysize','2048','-validity','10000','-dname','CN=HyperBack Test')
}
Invoke-Checked "$tools/apksigner.bat" @('sign','--ks',$key,'--ks-pass','pass:android','--out',$apk,"$build/aligned.apk")
Invoke-Checked "$tools/apksigner.bat" @('verify','--verbose',$apk)
Invoke-Checked "$tools/aapt.exe" @('list',$apk)
