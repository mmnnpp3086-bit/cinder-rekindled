# Generates blockstates, models, loot tables, tags and lang files for all regenerating ores.
# Run from anywhere:  powershell -ExecutionPolicy Bypass -File tools\generate-resources.ps1
$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot '..\src\main\resources'
$ns = 'regen_nodes'
$utf8 = New-Object System.Text.UTF8Encoding($false)

function Write-Json($path, $text) {
    $full = Join-Path $root $path
    New-Item -ItemType Directory -Force (Split-Path $full) | Out-Null
    [IO.File]::WriteAllText($full, $text, $utf8)
}

# name | texture (or "column:side,end") | depleted base | tool tier | loot table | optional mod | EN | DE | DE gender (n/m)
$ores = @(
    @('coal_ore','minecraft:block/coal_ore','stone','wood','minecraft:blocks/coal_ore','','Coal Ore','Kohleerz','n'),
    @('deepslate_coal_ore','minecraft:block/deepslate_coal_ore','deepslate','wood','minecraft:blocks/deepslate_coal_ore','','Deepslate Coal Ore','Tiefenschiefer-Kohleerz','n'),
    @('copper_ore','minecraft:block/copper_ore','stone','stone','minecraft:blocks/copper_ore','','Copper Ore','Kupfererz','n'),
    @('deepslate_copper_ore','minecraft:block/deepslate_copper_ore','deepslate','stone','minecraft:blocks/deepslate_copper_ore','','Deepslate Copper Ore','Tiefenschiefer-Kupfererz','n'),
    @('iron_ore','minecraft:block/iron_ore','stone','stone','minecraft:blocks/iron_ore','','Iron Ore','Eisenerz','n'),
    @('deepslate_iron_ore','minecraft:block/deepslate_iron_ore','deepslate','stone','minecraft:blocks/deepslate_iron_ore','','Deepslate Iron Ore','Tiefenschiefer-Eisenerz','n'),
    @('gold_ore','minecraft:block/gold_ore','stone','iron','minecraft:blocks/gold_ore','','Gold Ore','Golderz','n'),
    @('deepslate_gold_ore','minecraft:block/deepslate_gold_ore','deepslate','iron','minecraft:blocks/deepslate_gold_ore','','Deepslate Gold Ore','Tiefenschiefer-Golderz','n'),
    @('redstone_ore','minecraft:block/redstone_ore','stone','iron','minecraft:blocks/redstone_ore','','Redstone Ore','Redstone-Erz','n'),
    @('deepslate_redstone_ore','minecraft:block/deepslate_redstone_ore','deepslate','iron','minecraft:blocks/deepslate_redstone_ore','','Deepslate Redstone Ore','Tiefenschiefer-Redstone-Erz','n'),
    @('lapis_ore','minecraft:block/lapis_ore','stone','stone','minecraft:blocks/lapis_ore','','Lapis Lazuli Ore','Lapislazulierz','n'),
    @('deepslate_lapis_ore','minecraft:block/deepslate_lapis_ore','deepslate','stone','minecraft:blocks/deepslate_lapis_ore','','Deepslate Lapis Lazuli Ore','Tiefenschiefer-Lapislazulierz','n'),
    @('diamond_ore','minecraft:block/diamond_ore','stone','iron','minecraft:blocks/diamond_ore','','Diamond Ore','Diamanterz','n'),
    @('deepslate_diamond_ore','minecraft:block/deepslate_diamond_ore','deepslate','iron','minecraft:blocks/deepslate_diamond_ore','','Deepslate Diamond Ore','Tiefenschiefer-Diamanterz','n'),
    @('emerald_ore','minecraft:block/emerald_ore','stone','iron','minecraft:blocks/emerald_ore','','Emerald Ore','Smaragderz','n'),
    @('deepslate_emerald_ore','minecraft:block/deepslate_emerald_ore','deepslate','iron','minecraft:blocks/deepslate_emerald_ore','','Deepslate Emerald Ore','Tiefenschiefer-Smaragderz','n'),
    @('nether_gold_ore','minecraft:block/nether_gold_ore','netherrack','wood','minecraft:blocks/nether_gold_ore','','Nether Gold Ore','Nethergolderz','n'),
    @('nether_quartz_ore','minecraft:block/nether_quartz_ore','netherrack','wood','minecraft:blocks/nether_quartz_ore','','Nether Quartz Ore','Netherquarzerz','n'),
    @('ancient_debris','column:minecraft:block/ancient_debris_side,minecraft:block/ancient_debris_top','netherrack','diamond','minecraft:blocks/ancient_debris','','Ancient Debris','Antiker Schutt','m'),
    @('zinc_ore','create:block/zinc_ore','stone','iron','create:blocks/zinc_ore','create','Zinc Ore','Zinkerz','n'),
    @('deepslate_zinc_ore','create:block/deepslate_zinc_ore','deepslate','iron','create:blocks/deepslate_zinc_ore','create','Deepslate Zinc Ore','Tiefenschiefer-Zinkerz','n')
)

function Model-Json($tex) {
    if ($tex.StartsWith('column:')) {
        $parts = $tex.Substring(7).Split(',')
        return "{`n  `"parent`": `"minecraft:block/cube_column`",`n  `"textures`": {`n    `"side`": `"$($parts[0])`",`n    `"end`": `"$($parts[1])`"`n  }`n}`n"
    }
    return "{`n  `"parent`": `"minecraft:block/cube_all`",`n  `"textures`": {`n    `"all`": `"$tex`"`n  }`n}`n"
}

$depletedTex = @{
    'stone'      = 'minecraft:block/stone'
    'deepslate'  = 'column:minecraft:block/deepslate,minecraft:block/deepslate_top'
    'netherrack' = 'minecraft:block/netherrack'
}

$en = [ordered]@{ "itemGroup.$ns" = 'Regen Nodes' }
$de = [ordered]@{ "itemGroup.$ns" = 'Regen Nodes' }
$tags = @{ 'mineable/pickaxe' = @(); 'needs_stone_tool' = @(); 'needs_iron_tool' = @(); 'needs_diamond_tool' = @(); 'wither_immune' = @(); 'dragon_immune' = @() }

function Tag-Entry($id, $optional) {
    if ($optional) { return "{ `"id`": `"$id`", `"required`": false }" }
    return "`"$id`""
}

foreach ($o in $ores) {
    $name, $tex, $base, $tier, $loot, $mod, $enName, $deName, $gender = $o
    $dep = "depleted_$name"
    $opt = $mod -ne ''

    foreach ($b in @($name, $dep)) {
        Write-Json "assets/$ns/blockstates/$b.json" "{`n  `"variants`": {`n    `"`": { `"model`": `"${ns}:block/$b`" }`n  }`n}`n"
        Write-Json "assets/$ns/models/item/$b.json" "{`n  `"parent`": `"${ns}:block/$b`"`n}`n"
    }
    Write-Json "assets/$ns/models/block/$name.json" (Model-Json $tex)
    Write-Json "assets/$ns/models/block/$dep.json" (Model-Json $depletedTex[$base])

    # loot: reuse the original ore's loot table (fortune, silk touch -> original vanilla/create ore)
    Write-Json "data/$ns/loot_table/blocks/$name.json" @"
{
  "type": "minecraft:block",
  "pools": [
    {
      "rolls": 1,
      "bonus_rolls": 0,
      "entries": [
        { "type": "minecraft:loot_table", "value": "$loot" }
      ]
    }
  ],
  "random_sequence": "${ns}:blocks/$name"
}
"@

    $tags['mineable/pickaxe'] += (Tag-Entry "${ns}:$name" $opt)
    if ($tier -ne 'wood') { $tags["needs_${tier}_tool"] += (Tag-Entry "${ns}:$name" $opt) }
    foreach ($b in @($name, $dep)) {
        $tags['wither_immune'] += (Tag-Entry "${ns}:$b" $opt)
        $tags['dragon_immune'] += (Tag-Entry "${ns}:$b" $opt)
    }

    $en["block.$ns.$name"] = "Regenerating $enName"
    $en["block.$ns.$dep"] = "Depleted $enName"
    if ($gender -eq 'm') {
        $de["block.$ns.$name"] = "Regenerierender $deName"
        $de["block.$ns.$dep"] = "Ersch$([char]0x00F6)pfter $deName"
    } else {
        $de["block.$ns.$name"] = "Regenerierendes $deName"
        $de["block.$ns.$dep"] = "Ersch$([char]0x00F6)pftes $deName"
    }
}

foreach ($t in $tags.Keys) {
    $values = ($tags[$t] | ForEach-Object { "    $_" }) -join ",`n"
    Write-Json "data/minecraft/tags/block/$t.json" "{`n  `"replace`": false,`n  `"values`": [`n$values`n  ]`n}`n"
}

function Lang-Json($map) {
    $lines = foreach ($k in $map.Keys) { "  `"$k`": `"$($map[$k])`"" }
    return "{`n" + ($lines -join ",`n") + "`n}`n"
}
Write-Json "assets/$ns/lang/en_us.json" (Lang-Json $en)
Write-Json "assets/$ns/lang/de_de.json" (Lang-Json $de)

Write-Host "Generated resources for $($ores.Count) ores."
