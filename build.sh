#!/usr/bin/env bash
# Compila o ViaCheck e gera dist/viacheck.jar
#   ./build.sh test   -> roda testes das regras e compila o plugin
#   ./build.sh        -> idem
# Variáveis:
#   JOSM_JAR=/caminho/josm.jar   usa um JAR local do JOSM em vez de baixar
#   JAVA_RELEASE=17              nível de bytecode (padrão 17; use 21 se preferir)
set -euo pipefail
cd "$(dirname "$0")"

VERSION="${VERSION:-1.9.1}"
MAINVERSION="19678"
RELEASE="${JAVA_RELEASE:-17}"
PKG="org/openstreetmap/josm/plugins/viacheck"
JOSM_JAR="${JOSM_JAR:-lib/josm-tested.jar}"

rm -rf build dist
mkdir -p build/test build/classes dist lib

echo "==> Testando regras de nomes (sem JOSM)"
PURE="NameRules NameCepRules Numerals TypoRules RoadRefRules CepRules CnefeLink AbbrevSet StatusStore ViaKind NameVerdict NameClassifier OverpassSearch"
PURE_SRC=""
for c in $PURE; do PURE_SRC="$PURE_SRC src/main/java/$PKG/$c.java"; done
javac --release "$RELEASE" -encoding UTF-8 -d build/test $PURE_SRC \
  "src/test/java/$PKG/NameRulesTest.java" "src/test/java/$PKG/NameClassifierTest.java"
java -cp build/test org.openstreetmap.josm.plugins.viacheck.NameRulesTest
java -cp build/test org.openstreetmap.josm.plugins.viacheck.NameClassifierTest

if [ ! -f "$JOSM_JAR" ]; then
  echo "==> Baixando JOSM (referência de compilação) para $JOSM_JAR"
  curl -fL -o "$JOSM_JAR" "https://josm.openstreetmap.de/josm-tested.jar"
fi

echo "==> Compilando plugin contra $JOSM_JAR"
javac --release "$RELEASE" -encoding UTF-8 -Xlint:all -cp "$JOSM_JAR" -d build/classes \
  src/main/java/$PKG/*.java

cp LICENSE build/classes/
cat > build/MANIFEST.MF <<EOF
Manifest-Version: 1.0
Plugin-Class: org.openstreetmap.josm.plugins.viacheck.ViaCheckPlugin
Plugin-Description: ViaCheck-Busca(Overpass) - QA de nomes de vias e CEPs do Brasil: busca por estado, município e bairro via Overpass, com correção revisada.
Plugin-Link: https://github.com/mapaslivre/Viacheck-busca
Plugin-Version: $VERSION
Plugin-Mainversion: $MAINVERSION
Plugin-Date: $(date +%Y-%m-%d)
Author: Raphael de Assis (raphaelmirc) <raphael@umbraosm.com.br>
Plugin-Early: false
EOF

jar cfm dist/viacheck.jar build/MANIFEST.MF -C build/classes .
echo "==> Pronto: dist/viacheck.jar"
