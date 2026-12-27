param($Rev,$Arq='ProvaCabos',$Classe=$Arq)
$s="$env:TEMP\claude\s\983406654098\scratchpad"; $p="$Rev\versions\1.7.10"; $d="$p\src\main\java\io\github\miguelsilvaporto\sccport\prova"; New-Item -ItemType Directory -Force $d | Out-Null; Copy-Item "$s\port\$Arq.java" "$d\$Classe.java" -Force
Set-Location $p; & .\gradlew.bat runClient --console=plain *> "$s\port\$Arq.log"; "cliente codigo $LASTEXITCODE"
Select-String "$s\port\$Arq.log" -Pattern '\[PROVA\]|error:|Already tesselating|FATAL' | %{ $q=$_.Line -replace '^.*?\[PROVA\]','[PROVA]'; $q.Substring(0,[Math]::Min(260,$q.Length)) }
if(!(Select-String "$s\port\$Arq.log" -Pattern '\[PROVA\] FIM' -Quiet)){ Get-Content "$s\port\$Arq.log" -Tail 30 }; 'PROVA TERMINOU'