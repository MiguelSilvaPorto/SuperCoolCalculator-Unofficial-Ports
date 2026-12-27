# Tests the integration branch, saves it, films our side again and joins both sides. The original's film is reused.
param($Msg,$Pasta)
$s=$PSScriptRoot; $v="$(Split-Path $s)\video"; $r="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports\.worktrees"; $w="$r\recipe-bar"; $j="$r\jogo-terminal"
$o=@(& "$s\testa.ps1" -W $w -Salva -Msg $Msg); $o | Select-Object -Last 25
$l=$o | Select-String 'codigo (\d+) em .*falhas (\d+)' | Select-Object -Last 1; if(!$l -or $l.Matches[0].Groups[1].Value -ne '0' -or $l.Matches[0].Groups[2].Value -ne '0'){ 'TESTES NAO PASSARAM'; exit 1 }
if(@(git -C $w status --porcelain).Count){ 'ha mudancas sem salvar'; exit 1 }
$x="$j\versions\1.7.10\src\main\java\io\github\miguelsilvaporto\sccport\prova"; if(Test-Path $x){ [IO.Directory]::Delete($x,$true) }
git -C $j checkout -q --detach (git -C $w rev-parse HEAD); if($LASTEXITCODE){ exit 1 }
foreach($p in "$v\quadros\nosso","$s\revisao\ProvaVideo","$v\pronto"){ if(Test-Path $p){ Get-ChildItem $p -File | ForEach-Object { [IO.File]::Delete($_.FullName) } } }
& "$s\filma-nosso.ps1"; python "$v\junta.py" $v; powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$v\mp4.ps1" -Pasta "$v\pronto"
$g="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SCC videos de comparacao\$Pasta"; [void][IO.Directory]::CreateDirectory($g); Get-ChildItem "$v\pronto" -Filter *.mp4 | Copy-Item -Destination $g -Force; "guardados $(@(Get-ChildItem $g -Filter *.mp4).Count) em $g"
