param([switch]$UseCam55,[Parameter(Mandatory=$true)][string]$ApkDir,[string]$Cam55Apk="",[string]$ProCamApk="",[string]$ProGalApk="",[string]$StdCamApk="",[string]$StdGalApk="")
$ErrorActionPreference='Stop'
$java='D:\AndroidDev\jdk-17.0.21.1+2\bin'
$bt='D:\AndroidDev\sdk\build-tools\35.0.0'
$apk=Join-Path $PSScriptRoot 'release\X300UltraX500Pro-0.5.22.14.apk'
$tmp=Join-Path $env:TEMP ('x500-check-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $tmp | Out-Null
& "$java\javac.exe" -encoding UTF-8 -d $tmp "$PSScriptRoot\src\PhotoSafety.java" "$PSScriptRoot\src\Profile.java" "$PSScriptRoot\src\DexLocator.java" "$PSScriptRoot\src\LutMath.java" "$PSScriptRoot\src\JpegSplice.java" "$PSScriptRoot\src\VideoLut.java" "$PSScriptRoot\src\MtkVideoRoute.java" "$PSScriptRoot\src\MtkHlgLut.java" "$PSScriptRoot\src\MtkCubeLut.java" "$PSScriptRoot\src\WatermarkConfig.java" "$PSScriptRoot\tests\Verify.java" "$PSScriptRoot\tests\GateTest.java"
if($LASTEXITCODE){throw 'javac'}
$verifyArgs=@("$ApkDir\com.android.camera.apk","$ApkDir\com.vivo.gallery.apk",$apk)
if($Cam55Apk -and (Test-Path $Cam55Apk)){$verifyArgs+=$Cam55Apk}
if($verifyArgs.Count -eq 4 -and $ProCamApk -and (Test-Path $ProCamApk) -and $ProGalApk -and (Test-Path $ProGalApk)){$verifyArgs+=$ProCamApk;$verifyArgs+=$ProGalApk}
if($verifyArgs.Count -eq 6 -and $StdCamApk -and (Test-Path $StdCamApk) -and $StdGalApk -and (Test-Path $StdGalApk)){$verifyArgs+=$StdCamApk;$verifyArgs+=$StdGalApk}
if($UseCam55){
 $verifyArgs=@("--cam55","$ApkDir/VivoCamera_16.3.2.55.apk","$ApkDir/VivoGallery_11.0.8.6.apk",$apk)
 & "$java/java.exe" -cp $tmp cn.pd2547.x500.GateTest $verifyArgs[1] $verifyArgs[2]
 if($LASTEXITCODE){throw 'baseline compatibility'}
}
& "$java\java.exe" -cp $tmp cn.pd2547.x500.Verify @verifyArgs
if($LASTEXITCODE){throw 'profile'}
& "$java\java.exe" -jar "$bt\lib\apksigner.jar" verify --verbose $apk
if($LASTEXITCODE){throw 'signing'}
& "$bt\zipalign.exe" -c -p 4 $apk
if($LASTEXITCODE){throw 'alignment'}
Add-Type -AssemblyName System.IO.Compression.FileSystem
[IO.Compression.ZipFile]::ExtractToDirectory($apk,"$tmp\apk")
$entry=(Get-Content "$tmp\apk\META-INF\xposed\java_init.list" -Raw).Trim()
if ($entry -ne 'cn.pd2547.x500.Entry'){throw 'entry'}
$classes=& "$bt\dexdump.exe" "$tmp\apk\classes.dex" | Select-String 'Class descriptor' | ForEach-Object {$_.Line}
if(!($classes -match 'Lcn/pd2547/x500/Entry;') -or !($classes -match 'Lcn/pd2547/x500/Panel;') -or !($classes -match 'Lcn/pd2547/x500/DexLocator;') -or !($classes -match 'Lcn/pd2547/x500/LutMath;') -or !($classes -match 'Lcn/pd2547/x500/JpegSplice;') -or !($classes -match 'Lcn/pd2547/x500/PhotoLut;') -or !($classes -match 'Lcn/pd2547/x500/VideoLut;') -or !($classes -match 'Lcn/pd2547/x500/MtkVideoStyle;') -or !($classes -match 'Lcn/pd2547/x500/MtkLookPainter;') -or !($classes -match 'Lcn/pd2547/x500/MtkHlgLut;') -or !($classes -match 'Lcn/pd2547/x500/MtkCubeLut;') -or !($classes -match 'Lcn/pd2547/x500/WatermarkConfig;') -or !($classes -match 'Lcn/pd2547/x500/WatermarkExt;') -or ($classes -match 'Lde/robv/android/xposed/')){throw 'classes'}
Write-Output 'PASS entry, DEX, stubs excluded, alignment'
Get-FileHash $apk | Select-Object -ExpandProperty Hash
