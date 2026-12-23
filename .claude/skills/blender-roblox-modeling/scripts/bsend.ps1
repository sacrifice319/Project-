# Run a Python file in the open Blender:  & bsend.ps1 -File script.py   (no file: connection test)
param([string]$File)
$port = if ($env:BLACKMOOR_BRIDGE_PORT) { [int]$env:BLACKMOOR_BRIDGE_PORT } else { 9876 }
if ($File) { $code = [IO.File]::ReadAllText((Resolve-Path -LiteralPath $File -ErrorAction Stop).ProviderPath, [Text.Encoding]::UTF8) }
else { $code = "print('bridge ok, Blender', bpy.app.version_string)" }
$json = @{code = $code} | ConvertTo-Json -Compress
try { $cl = New-Object Net.Sockets.TcpClient('127.0.0.1', $port) }
catch { Write-Output "No Blender bridge on port $port. Is Blender open with the add-on ticked?"; exit 1 }
$s = $cl.GetStream()
$b = [Text.Encoding]::UTF8.GetBytes($json + "`n" + [char]0)
$s.Write($b, 0, $b.Length)
$r = New-Object IO.StreamReader($s, [Text.Encoding]::UTF8)
$res = $r.ReadToEnd() | ConvertFrom-Json
$cl.Close()
Write-Output $res.output
if (-not $res.ok) { exit 1 }
