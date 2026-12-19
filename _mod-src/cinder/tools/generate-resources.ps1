# Generates blockstates, models, loot tables, tags, lang files and copies the Raid Potion effect icon.
# Usage: powershell -File tools\generate-resources.ps1 -MinecraftJar <path to minecraft-1.21.1-client.jar>
param([Parameter(Mandatory = $true)][string]$MinecraftJar)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

$res = Join-Path $PSScriptRoot '..\src\main\resources'
$assets = Join-Path $res 'assets\cinder'
$data = Join-Path $res 'data'

function Write-Json($path, $text) {
    New-Item -ItemType Directory -Force (Split-Path $path) | Out-Null
    [IO.File]::WriteAllText($path, $text, (New-Object Text.UTF8Encoding($false)))
}

# clean previously generated assets (old tinted textures/models)
foreach ($d in 'textures', 'models', 'blockstates') {
    $p = Join-Path $assets $d
    if (Test-Path $p) { Remove-Item -Recurse -Force $p }
}

$teams = [ordered]@{ blue = 'Blue Waystone'; red = 'Red Waystone'; lime = 'Lime Waystone'; orange = 'Orange Waystone' }

$lang = [ordered]@{
    'itemGroup.cinder'        = 'Cinder'
    'item.cinder.raid_potion' = 'Raid Potion'
    'effect.cinder.raid'      = 'Raid'
}

foreach ($id in $teams.Keys) {
    $block = "${id}_waystone"

    # blockstate: reuse the original Waystones models -> looks exactly like the normal waystone
    $variants = @()
    foreach ($fy in @(@('north', 0), @('east', 90), @('south', 180), @('west', 270))) {
        foreach ($half in @(@('lower', 'bottom'), @('upper', 'top'))) {
            $rot = if ($fy[1] -ne 0) { ", `"y`": $($fy[1])" } else { '' }
            $variants += "    `"facing=$($fy[0]),half=$($half[0])`": { `"model`": `"waystones:block/waystone_$($half[1])`"$rot }"
        }
    }
    Write-Json (Join-Path $assets "blockstates\$block.json") ("{`n  `"variants`": {`n" + ($variants -join ",`n") + "`n  }`n}`n")
    Write-Json (Join-Path $assets "models\item\$block.json") "{`n  `"parent`": `"waystones:item/waystone`"`n}`n"

    # loot table: lower half drops the item (only reachable in creative because of waystone_lock)
    Write-Json (Join-Path $data "cinder\loot_table\blocks\$block.json") @"
{
  "type": "minecraft:block",
  "pools": [
    {
      "rolls": 1.0,
      "bonus_rolls": 0.0,
      "conditions": [
        { "condition": "minecraft:block_state_property", "block": "cinder:$block", "properties": { "half": "lower" } },
        { "condition": "minecraft:survives_explosion" }
      ],
      "entries": [ { "type": "minecraft:item", "name": "cinder:$block" } ]
    }
  ]
}
"@
    $lang["block.cinder.$block"] = $teams[$id]
}

# Raid Potion: Bad Omen look (ominous bottle item texture + bad_omen effect icon)
Write-Json (Join-Path $assets 'models\item\raid_potion.json') @"
{
  "parent": "minecraft:item/generated",
  "textures": {
    "layer0": "minecraft:item/ominous_bottle"
  }
}
"@
$zip = [IO.Compression.ZipFile]::OpenRead($MinecraftJar)
try {
    $iconDir = Join-Path $assets 'textures\mob_effect'
    New-Item -ItemType Directory -Force $iconDir | Out-Null
    [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('assets/minecraft/textures/mob_effect/bad_omen.png'), (Join-Path $iconDir 'raid.png'), $true)
} finally { $zip.Dispose() }

# Banner Stone (lodestone look) + team banner names
Write-Json (Join-Path $assets 'blockstates\banner_stone.json') "{`n  `"variants`": { `"`": { `"model`": `"cinder:block/banner_stone`" } }`n}`n"
Write-Json (Join-Path $assets 'models\block\banner_stone.json') @"
{
  "parent": "minecraft:block/cube_column",
  "textures": {
    "end": "minecraft:block/lodestone_top",
    "side": "minecraft:block/lodestone_side"
  }
}
"@
Write-Json (Join-Path $assets 'models\item\banner_stone.json') "{`n  `"parent`": `"cinder:block/banner_stone`"`n}`n"
Write-Json (Join-Path $data 'cinder\loot_table\blocks\banner_stone.json') @"
{
  "type": "minecraft:block",
  "pools": [
    {
      "rolls": 1.0,
      "bonus_rolls": 0.0,
      "conditions": [ { "condition": "minecraft:survives_explosion" } ],
      "entries": [ { "type": "minecraft:item", "name": "cinder:banner_stone" } ]
    }
  ]
}
"@
$lang['block.cinder.banner_stone'] = 'Banner Stone'
$lang['item.cinder.blue_team_banner'] = 'Blue Team Banner'
$lang['item.cinder.red_team_banner'] = 'Red Team Banner'
$lang['item.cinder.lime_team_banner'] = 'Lime Team Banner'
$lang['item.cinder.orange_team_banner'] = 'Orange Team Banner'
$lang['item.cinder.enemy_team_banner'] = 'Enemy Banner'

# tags: make them real waystones (teleport target, pickaxe, waystone_lock via #waystones:waystones)
$blockList = ($teams.Keys | ForEach-Object { "    `"cinder:${_}_waystone`"" }) -join ",`n"
$tagBody = "{`n  `"replace`": false,`n  `"values`": [`n$blockList`n  ]`n}`n"
Write-Json (Join-Path $data 'waystones\tags\block\waystones.json') $tagBody
Write-Json (Join-Path $data 'waystones\tags\block\is_teleport_target.json') $tagBody
Write-Json (Join-Path $data 'waystones\tags\item\waystones.json') $tagBody
Write-Json (Join-Path $data 'minecraft\tags\block\mineable\pickaxe.json') "{`n  `"replace`": false,`n  `"values`": [`n$blockList,`n    `"cinder:banner_stone`"`n  ]`n}`n"
# Banner Stone unbreakable outside creative (handled by the waystone_lock mod)
Write-Json (Join-Path $data 'waystone_lock\tags\block\unbreakable.json') "{`n  `"replace`": false,`n  `"values`": [ `"cinder:banner_stone`" ]`n}`n"

$langJson = "{`n" + (($lang.Keys | ForEach-Object { "  `"$_`": `"$($lang[$_])`"" }) -join ",`n") + "`n}`n"
Write-Json (Join-Path $assets 'lang\en_us.json') $langJson
Write-Json (Join-Path $assets 'lang\de_de.json') $langJson

Write-Host 'Resources generated.'
