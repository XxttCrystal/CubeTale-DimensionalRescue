# Run only with the game closed. Supply the instance directory containing config/ and mods/.
[CmdletBinding(SupportsShouldProcess)]
param([Parameter(Mandatory)][string]$GameDir)
$ErrorActionPreference = 'Stop'
$root = (Get-Item -LiteralPath $GameDir).FullName
$config = Join-Path $root 'config'
$file = Join-Path $config 'fml.toml'
$dir = Join-Path $config 'cubetale-backups'
$marker = Join-Path $config 'cubetale-startup.toml'
foreach ($path in @($config, $file, $dir, $marker)) {
    if ((Test-Path -LiteralPath $path) -and ((Get-Item -LiteralPath $path -Force).Attributes -band [IO.FileAttributes]::ReparsePoint)) {
        throw "Refusing linked path $path"
    }
}
$utf8 = [Text.UTF8Encoding]::new($false, $true)
$source = $utf8.GetString([IO.File]::ReadAllBytes($file))
# Accept only FML's simple, top-level, quoted setting. Preserve other bytes including BOM and line endings.
$pattern = [regex]'(?m)^[\uFEFF \t]*earlyWindowProvider[ \t]*=[ \t]*"(?<provider>[^"\r\n]*)"[ \t]*(?:#[^\r\n]*)?\r?$'
$found = $pattern.Matches($source)
if ($found.Count -ne 1 -or $source.Substring(0, $found[0].Index) -match '(?m)^[\uFEFF \t]*\[' -or $source.Contains('"""') -or $source.Contains("'''")) {
    throw 'Unexpected fml.toml format. Check earlyWindowProvider manually.'
}
$value = $found[0].Groups['provider']
if ($value.Value -cne 'cubetale_end_margin') {
    Write-Output 'No change. CubeTale is not selected.'
    return
}
if (-not $PSCmdlet.ShouldProcess($file, 'Back up and restore the default NeoForge window')) { return }
[IO.Directory]::CreateDirectory($dir) | Out-Null
$id = [Guid]::NewGuid().ToString('N')
$backup = Join-Path $dir "fml.toml.before-restore-$id.bak"
$temp = Join-Path $config "fml.toml.$id.tmp"
$updated = $source.Remove($value.Index, $value.Length).Insert($value.Index, 'fmlearlywindow')
if (-not [IO.File]::Exists($marker)) {
    $stream = [IO.File]::Open($marker, [IO.FileMode]::CreateNew)
    try {
        $bytes = $utf8.GetBytes("initialized = true" + [Environment]::NewLine + "autoConfigured = false" + [Environment]::NewLine)
        $stream.Write($bytes, 0, $bytes.Length)
    } finally { $stream.Dispose() }
}
try {
    [IO.File]::WriteAllBytes($temp, $utf8.GetBytes($updated))
    if ($utf8.GetString([IO.File]::ReadAllBytes($file)) -cne $source) { throw 'Configuration changed during restore.' }
    [IO.File]::Replace($temp, $file, $backup)
    Write-Output "Default window restored. Backup saved to $backup"
} finally {
    if ([IO.File]::Exists($temp)) { [IO.File]::Delete($temp) }
}
