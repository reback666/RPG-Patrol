param(
    [string]$GameRoot = (Join-Path $env:APPDATA '.minecraft'),
    [string]$Profile = '1.12.2-Forge_14.23.5.2864',
    [string]$Jdk = 'C:\Program Files\Java\jdk-17',
    [switch]$SkipLogicChecks,
    [switch]$CheckUi
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$project = Split-Path $PSScriptRoot -Parent
Set-Location -LiteralPath $project
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
$cache = Join-Path $env:USERPROFILE '.gradle\caches\forge_gradle'
$mapping = Join-Path $cache 'minecraft_repo\versions\1.12.2\mcp_mappings.tsrg'
$client = Join-Path $cache 'minecraft_repo\versions\1.12.2\client.jar'
$stable = Join-Path $cache 'maven_downloader\de\oceanlabs\mcp\mcp_stable\39-1.12\mcp_stable-39-1.12.zip'
$special = Join-Path $cache 'maven_downloader\net\md-5\SpecialSource\1.9.0\SpecialSource-1.9.0-shaded.jar'
$gson = Join-Path $GameRoot 'libraries\com\google\code\gson\gson\2.8.0\gson-2.8.0.jar'
$profileRoot = Join-Path $GameRoot "versions\$Profile"
$forge = Join-Path $GameRoot 'libraries\net\minecraftforge\forge\1.12.2-14.23.5.2864\forge-1.12.2-14.23.5.2864.jar'
$mixin = @(Get-ChildItem -LiteralPath (Join-Path $profileRoot 'mods') -Filter '*mixinbooter*.jar')
if ($mixin.Count -ne 1) { throw 'Exactly one installed MixinBooter JAR is required.' }
foreach ($file in @($mapping, $client, $stable, $special, $gson, $forge, (Join-Path $Jdk 'bin\javac.exe'))) {
    if (!(Test-Path -LiteralPath $file)) { throw "Missing build input: $file" }
}
New-Item -ItemType Directory -Force -Path build\tools, build\classes, build\test-classes, dist | Out-Null
Get-ChildItem -LiteralPath (Join-Path $project 'build\classes') -Recurse -File -Filter '*.class' | Remove-Item -Force
function Invoke-Java([string[]]$JavaArgs) {
    & (Join-Path $Jdk 'bin\java.exe') '-Dfile.encoding=UTF-8' @JavaArgs
    if ($LASTEXITCODE -ne 0) { throw "Java failed: $($JavaArgs[0])" }
}
function Invoke-Javac([string[]]$CompilerArgs) {
    & (Join-Path $Jdk 'bin\javac.exe') '-J-Dfile.encoding=UTF-8' @CompilerArgs
    if ($LASTEXITCODE -ne 0) { throw 'Compilation failed.' }
}
Invoke-Javac @('--release','8','-encoding','UTF-8','-cp',"$special;$gson",'-d','build\tools','tools\RemapJar.java')
Invoke-Javac @('--release','8','-encoding','UTF-8','-cp',"$special;$gson",'-d','build\tools','tools\PatchBaritoneFallback.java')
$toolClasspath = "build\tools;$special;$gson"
function Convert-Jar([string]$InputJar, [string]$OutputJar, [string]$Mode, [string]$Parents = $client) {
    Invoke-Java @('-cp',$toolClasspath,'RemapJar',$InputJar,$OutputJar,$mapping,$Mode,$Parents,$stable)
}
Convert-Jar 'libs\baritone-api-forge-1.2.19.jar' 'build\baritone-srg.jar' 'notch-srg'
Invoke-Java @('-cp',$toolClasspath,'PatchBaritoneFallback','build\baritone-srg.jar')
Convert-Jar $client 'build\minecraft-srg.jar' 'notch-srg'
Convert-Jar $forge 'build\forge-srg.jar' 'notch-srg'
Convert-Jar 'build\minecraft-srg.jar' 'build\minecraft-mcp.jar' 'srg-mcp' 'build\minecraft-srg.jar'
Convert-Jar 'build\forge-srg.jar' 'build\forge-mcp.jar' 'srg-mcp' 'build\minecraft-srg.jar'
Convert-Jar 'build\baritone-srg.jar' 'build\baritone-mcp.jar' 'srg-mcp' 'build\minecraft-srg.jar'
$launch = Get-Content -LiteralPath (Join-Path (Split-Path $GameRoot -Parent) 'PCL\LatestLaunch.bat') -Raw
$classpathMatch = [regex]::Match($launch, '(?s) -cp (.*?) -XX:')
if (!$classpathMatch.Success) { throw 'Launch PCL once to generate its dependency classpath.' }
$libraries = $classpathMatch.Groups[1].Value
$classpath = "build/forge-mcp.jar;build/minecraft-mcp.jar;build/baritone-mcp.jar;$($mixin[0].FullName);$libraries".Replace('\','/')
$sources = @(Get-ChildItem src\main\java -Recurse -Filter '*.java' | ForEach-Object { '"' + $_.FullName.Replace('\','/') + '"' })
$compileArgs = @('--release','8','-proc:none','-encoding','UTF-8','-cp',('"' + $classpath + '"'),'-d','build/classes') + $sources
[IO.File]::WriteAllLines((Join-Path $project 'build\compile.args'), $compileArgs, [Text.UTF8Encoding]::new($false))
Invoke-Javac @('@build/compile.args')
if (!$SkipLogicChecks) {
    Invoke-Javac @('--release','8','-encoding','UTF-8','-cp',"build\classes;$gson",'-d','build\test-classes','src\test\java\local\rpgpatrol\PatrolLogicCheck.java')
    Invoke-Java @('-cp',"build\test-classes;build\classes;$gson",'local.rpgpatrol.PatrolLogicCheck')
    Invoke-Javac @('--release','8','-encoding','UTF-8','-cp',"build\classes;$gson",'-d','build\test-classes','src\test\java\local\rpgpatrol\AutomationCheck.java')
    Invoke-Java @('-cp',"build\test-classes;build\classes;$gson",'local.rpgpatrol.AutomationCheck')
    Invoke-Javac @('--release','8','-proc:none','-encoding','UTF-8','-cp',"build/classes;$classpath",'-d','build/test-classes','src/test/java/local/rpgpatrol/EmergencyEscapeCheck.java')
    Invoke-Java @('-Djava.awt.headless=true','-cp',"build/test-classes;build/classes;$classpath",'local.rpgpatrol.EmergencyEscapeCheck')
    Invoke-Javac @('--release','8','-proc:none','-encoding','UTF-8','-cp',"build/classes;$classpath",'-d','build/test-classes','src/test/java/local/rpgpatrol/MenuAutomationCheck.java')
    Invoke-Java @('-Djava.awt.headless=true','-cp',"build/test-classes;build/classes;$classpath",'local.rpgpatrol.MenuAutomationCheck')
    if ($CheckUi) {
        Invoke-Javac @('--release','8','-proc:none','-encoding','UTF-8','-cp',"build/classes;$classpath",'-d','build/test-classes','src/test/java/local/rpgpatrol/PatrolScreenCheck.java')
        $nativePath = Join-Path $profileRoot "$Profile-natives"
        Invoke-Java @('-Djava.awt.headless=true',"-Djava.library.path=$nativePath",'-cp',"build/test-classes;build/classes;$classpath",'local.rpgpatrol.PatrolScreenCheck')
    }
}
& (Join-Path $Jdk 'bin\jar.exe') cf build\patrol-mcp.jar -C build\classes . -C src\main\resources .
if ($LASTEXITCODE -ne 0) { throw 'JAR creation failed.' }
Convert-Jar 'build\patrol-mcp.jar' 'build\patrol-srg.jar' 'mcp-srg' 'build\minecraft-mcp.jar'
$artifact = Join-Path $project 'dist\rpgpatrol-1.12.2-1.2.10.jar'
if (Test-Path -LiteralPath $artifact) { [IO.File]::Delete($artifact) }
$output = [IO.Compression.ZipFile]::Open($artifact, [IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($inputName in @('build\baritone-srg.jar','build\patrol-srg.jar')) {
        $inputZip = [IO.Compression.ZipFile]::OpenRead((Join-Path $project $inputName))
        try {
            foreach ($entry in $inputZip.Entries) {
                $name = $entry.FullName
                if ($name.EndsWith('/') -or $name -match '^(org/spongepowered/|org/objectweb/asm/)' -or ($name.StartsWith('META-INF/') -and $name -ne 'META-INF/services/baritone.api.IBaritoneProvider')) { continue }
                $destination = $output.CreateEntry($name)
                $sourceStream = $entry.Open(); $destinationStream = $destination.Open()
                try { $sourceStream.CopyTo($destinationStream) } finally { $sourceStream.Dispose(); $destinationStream.Dispose() }
            }
        } finally { $inputZip.Dispose() }
    }
    $manifest = $output.CreateEntry('META-INF/MANIFEST.MF')
    $writer = [IO.StreamWriter]::new($manifest.Open(), [Text.UTF8Encoding]::new($false))
    try { $writer.Write("Manifest-Version: 1.0`r`nImplementation-Title: RPG Patrol`r`nImplementation-Version: 1.2.10`r`nFMLCorePlugin: local.rpgpatrol.BaritoneMixinPlugin`r`nFMLCorePluginContainsFMLMod: true`r`n`r`n") } finally { $writer.Dispose() }
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($output, (Join-Path $project 'licenses\baritone\LICENSE'), 'licenses/baritone/LICENSE') | Out-Null
} finally { $output.Dispose() }
Write-Output "Built: $artifact"
