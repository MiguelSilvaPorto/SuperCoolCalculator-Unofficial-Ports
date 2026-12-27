param($Rev,$Arq="ProvaTela",[int]$Minutos=14)
# Abre uma COPIA do pacote completo, com tela, para o robo passear. Nunca mexe na instancia do jogador.
$s="$env:TEMP\claude\s\983406654098\scratchpad"; $p="$Rev\versions\1.7.10"; $x="$s\gtnh\cliente"; $d="$p\src\main\java\io\github\miguelsilvaporto\sccport\prova"
[void][IO.Directory]::CreateDirectory($d); [IO.File]::Copy("$s\port\$Arq.java","$d\ProvaCliente.java",$true)
Set-Location $p; & .\gradlew.bat assemble --console=plain *> "$s\port\prova-$Arq-build.log"; $c=$LASTEXITCODE; [IO.Directory]::Delete($d,$true); "montar codigo $c"
if($c){ Select-String "$s\port\prova-$Arq-build.log" -Pattern 'error:|FAILED|spotless' | Select-Object -First 15 | %{ $_.Line }; exit 1 }
$jar=Get-ChildItem build\libs\*.jar | ?{ $_.Name -notmatch 'dev|sources|api' } | Sort-Object LastWriteTime | Select-Object -Last 1; "$($jar.Name) $($jar.Length)"; [IO.File]::Copy($jar.FullName,"$x\mods\scc_prova.jar",$true)
$j="$env:APPDATA\PrismLauncher\java\java-runtime-epsilon\bin\java.exe"; $i=Get-Date
$pr=Start-Process $j -ArgumentList '@inicio.txt' -WorkingDirectory $x -RedirectStandardOutput "$x\prova.log" -RedirectStandardError "$x\prova.err" -NoNewWindow -PassThru
if(-not $pr.WaitForExit($Minutos*60000)){ "passou de $Minutos minutos, encerrei o jogo de teste"; $pr.Kill() }
"jogo terminou em $([int]((Get-Date)-$i).TotalSeconds)s codigo $($pr.ExitCode)"
Select-String "$x\prova.log" -Pattern '\[PROVA\]' | %{ $l=$_.Line -replace '^.*?\[PROVA\]','[PROVA]'; $l.Substring(0,[Math]::Min(300,$l.Length)) }
$av=@(Select-String "$x\prova.log","$x\prova.err" -Pattern 'AbstractMethodError|NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError.*sccport|scc_unofficial\]: .*(failed|Exception)|at .*sccport'); "AVISOS DO MOD: $($av.Count)"; $av | Select-Object -First 15 | %{ $_.Line.Substring(0,[Math]::Min(260,$_.Line.Length)) }
$cr=Get-ChildItem "$x\crash-reports" -ErrorAction SilentlyContinue | ?{ $_.LastWriteTime -gt $i } | Select-Object -Last 1; if($cr){ "CAIU: $($cr.Name)"; Get-Content $cr.FullName -TotalCount 25 }
'PROVA TELA TERMINOU'
