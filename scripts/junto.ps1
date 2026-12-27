$s=$PSScriptRoot; $r="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports"; $w="$r\.worktrees\recipe-bar"; $j="$r\.worktrees\jogo-terminal"
& "$s\testa.ps1" -W $w -Salva -Msg "Tidy the joined work"
Select-String "$s\junta.log" -Pattern 'error:|FAILED' | Select-Object -First 8 | %{ $_.Line }
if(@(git -C $w status --porcelain).Count){ 'sobraram mudancas'; git -C $w status --short | Select-Object -First 5 }
$p="$j\versions\1.7.10\src\main\java\io\github\miguelsilvaporto\sccport\prova"; if(Test-Path $p){ [IO.Directory]::Delete($p,$true) }; git -C $j checkout -q --detach (git -C $w rev-parse HEAD)
& "$s\revisao.ps1" -Rev $j -Provas ProvaAngulos,ProvaMelhoria,ProvaFerramentas,ProvaFeixe
'JUNTO TERMINOU'
