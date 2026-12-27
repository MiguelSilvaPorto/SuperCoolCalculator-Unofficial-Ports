# Opens a copy of the finished map with the exact jar the user has installed, to see that nothing is lost or crashes.
$s="$env:TEMP\claude\s\983406654098\scratchpad"; $x="$s\gtnh\test"; $nome='SCC_Copia_Jar_Do_Usuario'
$jar=Get-ChildItem "$env:APPDATA\PrismLauncher\instances\GT_New_Horizons_2.9.3_Java_17-26\.minecraft\mods" -Filter 'scc_unofficial*.jar'; "jar do jogo: $($jar.Name -join ', ')"; if(@($jar).Count -ne 1){ exit 1 }
if(Test-Path "$x\$nome"){ [IO.Directory]::Delete("\\?\$x\$nome",$true) }; Copy-Item "$s\port\mapa-pronto\SCC_Mapa_de_Testes" "$x\$nome" -Recurse
Copy-Item "$x\mods\scc_prova.jar" "$s\port\scc_prova.guarda" -Force; Copy-Item $jar.FullName "$x\mods\scc_prova.jar" -Force
$antes=[IO.File]::ReadAllText("$x\server.properties"); [IO.File]::WriteAllText("$x\server.properties",($antes -replace '(?m)^level-name=.*$',"level-name=$nome" -replace '(?m)^level-type=.*$','level-type=FLAT'))
try {
  $j=Get-ChildItem "$env:APPDATA\PrismLauncher\java\java-runtime-epsilon" -Recurse -Filter java.exe | Select-Object -First 1 -ExpandProperty FullName
  $pr=Start-Process $j -ArgumentList '-Dterminal.jline=false -Xms512M -Xmx6144M @unix_args.txt' -WorkingDirectory $x -RedirectStandardOutput "$x\prova.log" -RedirectStandardError "$x\prova.err" -NoNewWindow -PassThru
  $n=0; while(-not $pr.HasExited -and $n -lt 420 -and -not (Select-String "$x\prova.log" -Pattern 'Done \([0-9.,]+s\)' -Quiet)){ Start-Sleep 5; $n+=5 }
  "abriu em ${n}s, caiu: $($pr.HasExited)"; Start-Sleep 45; "ainda de pe: $(-not $pr.HasExited)"; if(-not $pr.HasExited){ $pr.Kill(); $pr.WaitForExit(20000) | Out-Null }
} finally { [IO.File]::WriteAllText("$x\server.properties",$antes); Copy-Item "$s\port\scc_prova.guarda" "$x\mods\scc_prova.jar" -Force }
$l=@(Select-String "$x\prova.log" -Pattern 'missing (block|item)|Skipping .*TileEntity|scc_unofficial.*(rror|xception)|at .*sccport|Missing mod'); "avisos $($l.Count)"; $l | Select-Object -First 10 | ForEach-Object { $_.Line.Substring(0,[Math]::Min(260,$_.Line.Length)) }
'ABRE TERMINOU'
