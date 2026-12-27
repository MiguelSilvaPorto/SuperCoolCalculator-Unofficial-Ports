$s=$PSScriptRoot; $r="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports"; $w="$r\.worktrees\recipe-bar"; $j="$r\.worktrees\jogo-terminal"
Set-Location $w
python -B "$s\muda.py" "versions/1.7.10"; if($LASTEXITCODE){ exit 1 }
git checkout -- versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/client/SccGui.java
python -B "$s\feixe.py" "versions/1.7.10" "$(Split-Path $s)\scc\x\assets\scc\textures\effect\beam.png"; if($LASTEXITCODE){ exit 1 }
python -B "$s\fazfeixe.py" $s; if($LASTEXITCODE){ exit 1 }
& "$s\testa.ps1" -W $w -Salva -Msg "Draw the harvester's beams like the original and keep marks among items steady and whole"
if(@(git -C $w status --porcelain).Count){ 'nao salvo'; Select-String "$s\junta.log" -Pattern 'error:|FAILED' | Select-Object -First 6 | %{ $_.Line }; exit 1 }
$p="$j\versions\1.7.10\src\main\java\io\github\miguelsilvaporto\sccport\prova"; if(Test-Path $p){ [IO.Directory]::Delete($p,$true) }; git -C $j checkout -q --detach (git -C $w rev-parse HEAD)
& "$s\revisao.ps1" -Rev $j -Provas ProvaFeixe,ProvaPisca,ProvaAbas
foreach($n in 'ProvaFeixe','ProvaPisca','ProvaAbas'){ "## $n"; Get-Content "$s\revisao-$n.txt" | ?{ $_ -match 'PROVA\]|error:' -and $_ -notmatch 'Screenshot' } | Select-Object -Last 12 | %{ $z=$_ -replace '^.*?\[PROVA\]',''; $z.Substring(0,[Math]::Min(300,$z.Length)) } }
'SEQUENCIA TERMINOU'
