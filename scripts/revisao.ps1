param([string]$Rev, [string[]]$Provas = @('ProvaPedido','ProvaCabos2','ProvaCliente6','ProvaFluido','ProvaFerramentas','ProvaEfeitos','ProvaTransfer','ProvaTransfer2','ProvaTerminais','ProvaCofreJogo','ProvaForja','ProvaMaquina','ProvaQuebra','ProvaFabricador','ProvaPecas','ProvaCeu','ProvaAbas','ProvaMelhoria','ProvaAngulos','ProvaArraste','ProvaPisca','ProvaFeixe','ProvaMontagem','ProvaVideo'))
# Passa todos os robos do jogo na mesma versao, um atras do outro. So o resumo sai aqui; as fotos ficam em revisao\<robo>.
$s = Split-Path $MyInvocation.MyCommand.Path; $v = "$Rev\versions\1.7.10"; $d = "$v\run\client\screenshots"; $ruins = @()
"versao $(git -C $Rev log -1 --format='%h %s')"
foreach ($n in $Provas) {
    if (!(Test-Path "$s\$n.java")) { "$n NAO EXISTE"; $ruins += $n; continue }
    $p = "$v\src\main\java\io\github\miguelsilvaporto\sccport\prova"; if (Test-Path $p) { [IO.Directory]::Delete($p, $true) }
    # o jogo lembra a ordenacao e os filtros da vez anterior; cada robo comeca do padrao
    $pref = "$v\run\client\config\scc_unofficial-client.properties"; if (Test-Path $pref) { [IO.File]::Delete($pref) }
    if ($n -eq "ProvaCliente6") { [IO.File]::WriteAllText($pref, "showCraftable=false`n") }
    $t0 = Get-Date; $o = @(& "$s\prova-cabos.ps1" -Rev $Rev -Arq $n -Classe ([regex]::Match([IO.File]::ReadAllText("$s\$n.java"),"public class (\w+)").Groups[1].Value) 2>&1 | ForEach-Object { "$_" })
    [IO.File]::WriteAllLines("$s\revisao-$n.txt", $o)
    $fim = $o | Where-Object { $_ -match '\[PROVA\] FIM' } | Select-Object -Last 1; $certos = @($o | Where-Object { $_ -match '\[PROVA\] CERTO' }).Count
    $bom = $fim -match 'FIM falhas=0\s*$' -and !@($o | Where-Object { $_ -match '\[PROVA\] ERRADO' }).Count; if (!$bom) { $ruins += $n }
    "$(if ($bom) { 'CERTO ' } else { 'ERRADO' }) $n : $certos certos, $([int]((Get-Date) - $t0).TotalSeconds) s, $fim"
    if (!$bom) { $o | Where-Object { $_ -match 'ERRADO|error:' } | Select-Object -First 8 | ForEach-Object { "    " + $_.Substring(0, [Math]::Min(300, $_.Length)) } }
    $f = "$s\revisao\$n"; [void][IO.Directory]::CreateDirectory($f);
    $rq = "$v\run\client\robo.quadros"; if ((Test-Path $rq) -and (Get-Item $rq).LastWriteTime -gt $t0) { [void][IO.Directory]::CreateDirectory("$s\videos"); [IO.File]::Copy($rq, "$s\videos\$n.quadros", $true); python "$s\video.py" $rq "$s\videos\$n.avi" 20; powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$s\mp4-robo.ps1" "$s\videos" "$n.avi"; [IO.File]::Delete("$s\videos\$n.avi") }
    if (Test-Path $d) { Get-ChildItem $d -Filter *.png | Where-Object { $_.LastWriteTime -gt $t0 } | ForEach-Object { [IO.File]::Copy($_.FullName, "$f\$($_.Name)", $true) } }
}
"REVISAO TERMINOU, com falha: $(if ($ruins) { $ruins -join ', ' } else { 'nenhuma' })"; exit $ruins.Count
