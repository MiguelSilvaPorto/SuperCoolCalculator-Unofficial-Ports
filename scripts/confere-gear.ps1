param($W)
# effects and modules of the original that no code of the port uses
$q="$W\versions\1.7.10\src\main\java"; $src=Get-ChildItem $q -Recurse -Filter *.java
foreach($n in 'GearEffect','StellarModule'){ $f=$src | ?{ $_.Name -eq "$n.java" } | Select-Object -First 1; if(!$f){ "$n nao existe"; continue }
 $falta=foreach($m in [regex]::Matches([IO.File]::ReadAllText($f.FullName),'(?m)^    ([A-Z_]+)\((Kind|")')){ $e=$m.Groups[1].Value; if(-not ($src | ?{ $_.Name -ne "$n.java" } | Select-String -Pattern "$n\.$e\b" -Quiet)){ $e } }; "$n sem uso: $($falta -join ', ')" }