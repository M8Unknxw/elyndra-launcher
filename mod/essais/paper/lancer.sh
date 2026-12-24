#!/bin/bash
# Prépare et démarre un vrai Paper (hors ligne, port 25599) avec le petit plugin d'essai. Usage : lancer.sh <dossier de travail> <version de Minecraft>
set -euo pipefail
ICI=$(cd "$(dirname "$0")" && pwd); D=$1; V=$2
mkdir -p "$D/plugins" "$D/classes"; cd "$D"
curl -fsS --retry 4 -A "elyndra-launcher-essais (https://github.com/M8Unknxw/elyndra-launcher)" "https://fill.papermc.io/v3/projects/paper/versions/$V/builds/latest" -o build.json
read -r URL SHA < <(python3 -I -c 'import json;d=json.load(open("build.json"))["downloads"]["server:default"];print(d["url"],d["checksums"]["sha256"])')
curl -fsS --retry 4 -A "elyndra-launcher-essais (https://github.com/M8Unknxw/elyndra-launcher)" "$URL" -o paper.jar
echo "$SHA  paper.jar" | sha256sum -c -
java -Dpaperclip.patchonly=true -jar paper.jar
javac -proc:none -encoding UTF-8 -d classes -cp "$(find libraries -name '*.jar' | tr '\n' ':')" "$ICI/EssaiEntree.java"
cp "$ICI/plugin.yml" "$ICI/config.yml" classes/
jar cf plugins/EssaiEntree.jar -C classes .
echo 'eula=true' > eula.txt
printf 'online-mode=false\nserver-ip=127.0.0.1\nserver-port=25599\nlevel-type=minecraft\\:flat\nspawn-protection=0\nview-distance=4\nmotd=Elyndra\\nB\\u00e2tissons Velika, pierre apr\\u00e8s pierre\n' > server.properties
nohup java -Xmx1500M -jar paper.jar nogui > paper.log 2>&1 &
for _ in $(seq 1 120); do grep -q 'Done (' paper.log && { echo "Paper prêt"; exit 0; }; sleep 1; done
tail -50 paper.log; exit 1
