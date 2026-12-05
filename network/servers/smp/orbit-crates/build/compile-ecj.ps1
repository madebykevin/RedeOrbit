$root = 'E:\RedeOrbit'
$src = 'E:\RedeOrbit\orbit-crates\src\net\redeorbit\crates\OrbitCrates.java'
$classes = 'E:\RedeOrbit\orbit-crates\build\classes'
$paper = Get-ChildItem "$env:USERPROFILE\.m2\repository\io\papermc\paper\paper-api" -Recurse -Filter 'paper-api-*.jar' | Where-Object Name -NotMatch 'sources' | Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName
$cp = ((Get-ChildItem "$root\libraries" -Recurse -Filter '*.jar').FullName -join ';') + ';' + $paper
& 'C:\Program Files\Java\jdk-25\bin\java.exe' -jar 'E:\RedeOrbit\orbit-crates\build\ecj.jar' -encoding UTF-8 -source 21 -target 21 -cp $cp -d $classes $src
