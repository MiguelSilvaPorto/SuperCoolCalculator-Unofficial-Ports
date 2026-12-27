$de="$env:TEMP\claude\s\983406654098\scratchpad\port\mapa-pronto\SCC_Mapa_de_Testes"
$para="$env:APPDATA\PrismLauncher\instances\GT_New_Horizons_2.9.3_Java_17-26\.minecraft\saves\SCC Mapa de Testes"
if(Test-Path $para){ "ja existe, nao mexo"; exit 1 }
Copy-Item $de $para -Recurse
"origem $(@(Get-ChildItem $de -Recurse -File).Count) arquivos, copiados $(@(Get-ChildItem $para -Recurse -File).Count), $([math]::Round((Get-ChildItem $para -Recurse -File | Measure-Object Length -Sum).Sum/1MB)) MB"
Get-ChildItem (Split-Path $para) | ForEach-Object Name
'ENTREGUE'
