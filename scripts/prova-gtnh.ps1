param($Rev,$Arq="ProvaCache",$Pac="craft")
$s="$env:TEMP\claude\s\983406654098\scratchpad"; $p="$Rev\versions\1.7.10"; $x="$s\gtnh\test"
Copy-Item "$s\port\$Arq.java" "$p\src\main\java\io\github\miguelsilvaporto\sccport\$Pac\$Arq.java" -Force
Set-Location $p; & .\gradlew.bat assemble --console=plain *> "$s\port\prova-$Arq-build.log"; "montar codigo $LASTEXITCODE"
if($LASTEXITCODE){ Select-String "$s\port\prova-$Arq-build.log" -Pattern 'error:|FAILED|spotless' | Select-Object -First 15 | %{ $_.Line }; exit 1 }
$jar=Get-ChildItem build\libs\*.jar | ?{ $_.Name -notmatch 'dev|sources|api' } | Sort-Object LastWriteTime | Select-Object -Last 1; "$($jar.Name) $($jar.Length)"
Copy-Item $jar.FullName "$x\mods\scc_prova.jar" -Force
$j=Get-ChildItem "$env:APPDATA\PrismLauncher\java\java-runtime-epsilon" -Recurse -Filter java.exe | Select-Object -First 1 -ExpandProperty FullName
$i=Get-Date; $pr=Start-Process $j -ArgumentList '-Dterminal.jline=false -Xms512M -Xmx6144M @unix_args.txt' -WorkingDirectory $x -RedirectStandardOutput "$x\prova.log" -RedirectStandardError "$x\prova.err" -NoNewWindow -PassThru
if(-not $pr.WaitForExit(540000)){ 'passou de 9 minutos, encerrei o servidor de teste'; $pr.Kill() }
"servidor terminou em $([int]((Get-Date)-$i).TotalSeconds)s"
Select-String "$x\prova.log" -Pattern '\[PROVA\]|Recipe cache' | %{ $l=$_.Line -replace '^.*?\[PROVA\]','[PROVA]'; $l.Substring(0,[Math]::Min(230,$l.Length)) }
$av=@(Select-String "$x\prova.log" -Pattern 'AbstractMethodError|NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError|Left out storage|scc_unofficial\]: .*(failed|Exception)'); "AVISOS DO MOD: $($av.Count)"; $av | Select-Object -First 12 | %{ $_.Line.Substring(0,[Math]::Min(300,$_.Line.Length)) }
'PROVA GTNH TERMINOU'