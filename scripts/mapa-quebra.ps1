param($Rev,$Arq='MapaTeste',[int]$Minutos=20,[switch]$Novo)
# Builds or opens the test map on the private test server. Its own level folder; server.properties is put back afterwards.
$s="$env:TEMP\claude\s\983406654098\scratchpad"; $p="$Rev\versions\1.7.10"; $x="$s\gtnh\test"; $nome='SCC_Prova_Quebrador'
$d="$p\src\main\java\io\github\miguelsilvaporto\sccport\craft\$Arq.java"; Copy-Item "$s\port\$Arq.java" $d -Force
try { Set-Location $p; & .\gradlew.bat assemble --console=plain *> "$s\port\prova-$Arq-build.log"; $c=$LASTEXITCODE } finally { [IO.File]::Delete($d) }
"montar codigo $c"; if($c){ Select-String "$s\port\prova-$Arq-build.log" -Pattern 'error:|FAILED|spotless' -Context 0,2 | Select-Object -First 25 | %{ $_.Line; $_.Context.PostContext }; exit 1 }
$jar=Get-ChildItem build\libs\*.jar | ?{ $_.Name -notmatch 'dev|sources|api' } | Sort-Object LastWriteTime | Select-Object -Last 1; Copy-Item $jar.FullName "$x\mods\scc_prova.jar" -Force
if($Novo -and (Test-Path "$x\$nome")){ [IO.Directory]::Delete("\\?\$x\$nome",$true) }
$antes=[IO.File]::ReadAllText("$x\server.properties")
$novoTexto=$antes -replace '(?m)^level-name=.*$',"level-name=$nome" -replace '(?m)^level-type=.*$','level-type=FLAT' -replace '(?m)^generate-structures=.*$','generate-structures=false' -replace '(?m)^gamemode=.*$','gamemode=1' -replace '(?m)^spawn-monsters=.*$','spawn-monsters=false' -replace '(?m)^spawn-animals=.*$','spawn-animals=false'
[IO.File]::WriteAllText("$x\server.properties",$novoTexto)
try {
  $j=Get-ChildItem "$env:APPDATA\PrismLauncher\java\java-runtime-epsilon" -Recurse -Filter java.exe | Select-Object -First 1 -ExpandProperty FullName
  $i=Get-Date; $pr=Start-Process $j -ArgumentList '-Dterminal.jline=false -Xms512M -Xmx6144M @unix_args.txt' -WorkingDirectory $x -RedirectStandardOutput "$x\prova.log" -RedirectStandardError "$x\prova.err" -NoNewWindow -PassThru
  if(-not $pr.WaitForExit($Minutos*60000)){ "passou de $Minutos minutos, encerrei"; $pr.Kill() }
} finally { [IO.File]::WriteAllText("$x\server.properties",$antes) }
"servidor terminou em $([int]((Get-Date)-$i).TotalSeconds)s"
Select-String "$x\prova.log" -Pattern '\[PROVA\]' | %{ $l=$_.Line -replace '^.*?\[PROVA\]',''; $l.Substring(0,[Math]::Min(420,$l.Length)) }
$av=@(Select-String "$x\prova.log" -Pattern 'AbstractMethodError|NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError|scc_unofficial\]: .*(failed|Exception)|at .*sccport'); "AVISOS DO MOD: $($av.Count)"; $av | Select-Object -First 12 | %{ $_.Line.Substring(0,[Math]::Min(240,$_.Line.Length)) }
'MAPA TERMINOU'

