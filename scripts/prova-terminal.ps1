param($Commit)
$s="$env:TEMP\claude\s\983406654098\scratchpad"; $repo="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SuperCoolCalculator-Unofficial-Ports"
& "$s\port\limpa.ps1" -Repo $repo -Commit $Commit
$p="$repo\.worktrees\rev-$(git -C $repo rev-parse --short $Commit)\versions\1.7.10"; $d="$p\src\main\java\io\github\miguelsilvaporto\sccport\prova"; New-Item -ItemType Directory -Force $d | Out-Null; Copy-Item "$s\port\ProvaCliente2.java" "$d\ProvaCliente.java" -Force
Set-Location $p; & .\gradlew.bat runClient --console=plain *> "$s\port\cliente2.log"; "cliente codigo $LASTEXITCODE"
Select-String "$s\port\cliente2.log" -Pattern '\[PROVA\]|error:' | %{ $q=$_.Line -replace '^.*?\[PROVA\]','[PROVA]'; $q.Substring(0,[Math]::Min(230,$q.Length)) }
if(!(Select-String "$s\port\cliente2.log" -Pattern '\[PROVA\] FIM' -Quiet)){ Get-Content "$s\port\cliente2.log" -Tail 25 }; Get-ChildItem "$p\run\client\screenshots" -Filter *.png | %{ $_.FullName }; 'PROVA TERMINOU'