#!/usr/bin/env bash
# Démarre un serveur jetable avec le pack de la Pull Request et signale ce qui ne va pas.
#   test-serveur.sh lancer  <dépôt> <dossier serveur> <rapport.md>
#   test-serveur.sh analyse <dossier serveur> <rapport.md>
set -uo pipefail

echouer() {   # titre, explication
  { echo "## ❌ $1"; echo; echo "$2"; } > "$REPORT"
  cat "$REPORT"
  exit 1
}

extrait() {   # titre, fichier contenant les lignes
  echo; echo "### $1"; echo; echo '```'; head -c 6000 "$2"; echo; echo '```'
}

analyse() {
  local log="$DIR/logs/latest.log" tmp problemes=0
  [ -f "$log" ] || log="$DIR/console.log"
  tmp=$(mktemp)
  : > "$REPORT.parts"

  if ! grep -q 'Done (' "$DIR/console.log" 2>/dev/null; then
    problemes=1
    grep -aE '/(ERROR|FATAL)\]|Exception|Caused by:|Missing or unsupported|Duplicate|requires ' "$log" | head -40 > "$tmp"
    [ -s "$tmp" ] || tail -40 "$DIR/console.log" > "$tmp"
    extrait "Le serveur n'a pas démarré" "$tmp" >> "$REPORT.parts"
  fi

  local crash
  crash=$(ls "$DIR"/crash-reports/*.txt 2>/dev/null | head -1)
  if [ -n "$crash" ]; then
    problemes=1
    head -60 "$crash" > "$tmp"
    extrait "Rapport de plantage" "$tmp" >> "$REPORT.parts"
  fi

  local script
  for script in startup server; do
    grep -a -A3 '\[ERROR\]' "$DIR/logs/kubejs/$script.log" 2>/dev/null | head -30 > "$tmp"
    if [ -s "$tmp" ]; then
      problemes=1
      extrait "Erreur dans un script KubeJS (${script}_scripts)" "$tmp" >> "$REPORT.parts"
    fi
  done

  grep -aE 'Failed to load datapacks|Parsing error loading|Couldn.t parse (element|data file)' "$log" 2>/dev/null | head -20 > "$tmp"
  if [ -s "$tmp" ]; then
    problemes=1
    extrait "Fichier de données illisible (recette, butin, tag…)" "$tmp" >> "$REPORT.parts"
  fi

  if [ "$problemes" = 0 ]; then
    echo "## ✅ Le serveur démarre correctement avec cette Pull Request" > "$REPORT"
  else
    {
      echo "## ❌ Le serveur de test a rencontré un problème"
      echo
      echo "Ne pas merger en l'état. Copie ce message à ton IA pour corriger, puis commit et push : la vérification se relance toute seule."
      cat "$REPORT.parts"
    } > "$REPORT"
  fi
  rm -f "$REPORT.parts" "$tmp"
  cat "$REPORT"
  return "$problemes"
}

lancer() {
  [ "${MINECRAFT_EULA:-}" = "true" ] || echouer "EULA non acceptée" \
    "Le propriétaire du repo doit lire https://aka.ms/MinecraftEULA puis créer la variable \`MINECRAFT_EULA\` = \`true\` (Settings → Secrets and variables → Actions → Variables)."

  local neo
  neo=$(grep -E '^neoforge *=' "$REPO/pack.toml" | cut -d'"' -f2)
  [ -n "$neo" ] || echouer "pack.toml illisible" "Version de NeoForge introuvable."
  mkdir -p "$DIR" && cd "$DIR" || exit 1

  curl -sfL -o installer.jar "https://maven.neoforged.net/releases/net/neoforged/neoforge/$neo/neoforge-$neo-installer.jar" \
    && java -jar installer.jar --installServer . > installation.log 2>&1 \
    || echouer "Installation de NeoForge impossible" "Problème de téléchargement : relance la vérification."
  curl -sfL -o bootstrap.jar https://github.com/packwiz/packwiz-installer-bootstrap/releases/latest/download/packwiz-installer-bootstrap.jar \
    || echouer "Téléchargement impossible" "Relance la vérification."

  # Le pack est servi depuis les fichiers de la Pull Request, pas depuis main.
  (cd "$REPO" && exec ~/go/bin/packwiz serve > "$DIR/serve.log" 2>&1) &
  local serve=$!
  sleep 5
  if ! java -jar bootstrap.jar -g -s server http://localhost:8080/pack.toml > packwiz.log 2>&1; then
    kill "$serve" 2>/dev/null
    echouer "Le pack ne s'installe pas" "$(echo '```'; tail -30 packwiz.log; echo '```')"
  fi
  kill "$serve" 2>/dev/null

  echo "eula=$MINECRAFT_EULA" > eula.txt
  printf 'online-mode=false\nlevel-type=minecraft\\:flat\nmax-tick-time=-1\n' > server.properties

  mkfifo entree
  java -Xmx3G "@libraries/net/neoforged/neoforge/$neo/unix_args.txt" nogui < entree > console.log 2>&1 &
  local serveur=$!
  exec 3> entree
  for _ in $(seq 1 420); do
    grep -q 'Done (' console.log && break
    kill -0 "$serveur" 2>/dev/null || break
    sleep 1
  done
  sleep 10
  if kill -0 "$serveur" 2>/dev/null; then
    echo stop >&3
    for _ in $(seq 1 60); do kill -0 "$serveur" 2>/dev/null || break; sleep 1; done
    kill -9 "$serveur" 2>/dev/null
  fi
  exec 3>&-
  analyse
}

case "${1:-}" in
  lancer)  REPO=$(realpath "$2"); DIR=$(realpath -m "$3"); REPORT=$(realpath -m "$4"); lancer ;;
  analyse) DIR=$2; REPORT=$3; analyse ;;
  *) echo "usage : $0 lancer|analyse ..."; exit 2 ;;
esac
