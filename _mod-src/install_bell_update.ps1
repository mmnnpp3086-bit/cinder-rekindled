# Copies the new Cinder.jar and cinder_arms-1.0.0.jar into mods\ as soon as the game is closed (old jars: _mod-src\_jar_backups\*.bak-before-deskbell).
param([int]$WaitHours = 0)
$root = Split-Path $PSScriptRoot
$jobs = @(
  @("$PSScriptRoot\cinder\build\libs\Cinder.jar", "$root\mods\Cinder.jar"),
  @("$PSScriptRoot\cinder_arms\build\libs\cinder_arms-1.0.0.jar", "$root\mods\cinder_arms-1.0.0.jar"))
$end = (Get-Date).AddHours($WaitHours)
while ($true) {
  $locked = $false
  foreach ($j in $jobs) { try { $s = [IO.File]::Open($j[1], 'Open', 'ReadWrite', 'None'); $s.Close() } catch { $locked = $true } }
  if (-not $locked) { break }
  if ((Get-Date) -ge $end) { Write-Output 'Minecraft is still running - close it first.'; exit 1 }
  Start-Sleep -Seconds 2
}
foreach ($j in $jobs) { Copy-Item $j[0] $j[1] -Force }
foreach ($j in $jobs) { if ((Get-FileHash $j[0]).Hash -ne (Get-FileHash $j[1]).Hash) { Write-Output "Copy failed: $($j[1])"; exit 1 } }
Write-Output 'Installed.'
