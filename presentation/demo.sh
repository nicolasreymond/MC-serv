#!/usr/bin/env bash
# Démo MC-serv pas à pas : chaque commande s'affiche, Entrée la lance.
#   Entrée = lancer   s = passer   q = quitter
# Usage, depuis n'importe où : ./presentation/demo.sh
#   DEMO_NO_OPEN=1   ne pas ouvrir les images
#   DEMO_PORT=7001   autre port (défaut 7000)
#   DEMO_FULL=1      toutes les étapes (par défaut : version courte, ~3 min,
#                    pour la présentation de 8 minutes)
#
# Le script lance un serveur et deux clients (A et B) qui restent connectés
# pendant toute la démo : après chaque commande, on voit la réponse du client
# et ce que le serveur a logué.

cd "$(dirname "$0")/.." || exit 1

JAR="$PWD/target/MC-serv.jar"
MCCLI_JAR="$PWD/../MC-cli/target/MC-cli.jar"
PORT="${DEMO_PORT:-7000}"
DEMO="$PWD/demo"

BOLD=$'\e[1m'; DIM=$'\e[2m'; GREEN=$'\e[32m'; YELLOW=$'\e[33m'
BLUE=$'\e[34m'; MAGENTA=$'\e[35m'; CYAN=$'\e[36m'; RESET=$'\e[0m'

# --- Affichage -------------------------------------------------------------

show() {
  [[ -n "$DEMO_NO_OPEN" ]] && return
  for f in "$@"; do xdg-open "$f" >/dev/null 2>&1 & done
}

title() { printf '\n%s== %s ==%s\n' "$BOLD$GREEN" "$1" "$RESET"; }

# step "description" "commande" [images ou dossiers à ouvrir ensuite...]
step() {
  printf '%s%s%s\n' "$DIM" "$1" "$RESET"
  printf '%s$ %s%s ' "$YELLOW" "$2" "$RESET"
  read -r -s -n 1 key
  echo
  case "$key" in
    q) echo "Fin de la démo."; exit 0 ;;
    s) echo "${DIM}(passé)${RESET}"; return ;;
  esac
  eval "$2"
  shift 2
  show "$@"
  echo
}

# extra : étape montrée seulement avec DEMO_FULL=1
extra() { [[ -n "$DEMO_FULL" ]] && step "$@"; return 0; }

# --- Serveur et clients persistants ----------------------------------------

declare -A OFFSET   # octets déjà affichés de chaque log
SERVER_PID=""; A_PID=""; B_PID=""

cleanup() {
  exec 3>&- 4>&- 2>/dev/null
  kill $A_PID $B_PID $SERVER_PID 2>/dev/null
  wait $A_PID $B_PID $SERVER_PID 2>/dev/null
}
trap cleanup EXIT
trap 'exit 130' INT

# Affiche ce qui a été ajouté à un fichier depuis le dernier appel.
# new_output <fichier> <préfixe coloré>
new_output() {
  local file=$1 prefix=$2 size
  size=$(wc -c < "$file")
  if (( size > ${OFFSET[$file]:-0} )); then
    tail -c +$(( ${OFFSET[$file]:-0} + 1 )) "$file" \
      | sed -e 's/^\(> \)*//' -e '/^$/d' -e "s/^/$prefix /"
  fi
  OFFSET[$file]=$size
}

server_log() { new_output "$DEMO/server.log" "${MAGENTA}|${RESET}"; }

# A / B "commande" : envoie une ligne au client persistant et montre la réponse
A() { send 3 "$DEMO/a.out" "${BLUE}[A]${RESET}" "$1"; }
B() { send 4 "$DEMO/b.out" "${CYAN}[B]${RESET}" "$1"; }
send() {
  local fd=$1 out=$2 prefix=$3 line=$4
  echo "$line" >&"$fd"
  sleep 0.8
  new_output "$out" "$prefix"
  server_log
}

# Montre ce que A, B et le serveur ont affiché depuis la dernière fois
peek() {
  new_output "$DEMO/a.out" "${BLUE}[A]${RESET}"
  new_output "$DEMO/b.out" "${CYAN}[B]${RESET}"
  server_log
}

# Connexion brute au serveur, sans client : on tape le protocole à la main.
raw() {
  printf "$1" | ncat --idle-timeout 1 localhost "$PORT" 2>/dev/null \
    | sed "s/^/${DIM}<<${RESET} /"
  server_log
}

# 8 clients envoient en même temps une image sous le même nom.
race() {
  local pids=() i
  for i in 1 2 3 4 5 6 7 8; do
    printf 'upload ../a/forest.bmp concurrent\n' \
      | (cd "$DEMO/b" && java -jar "$JAR" client -p "$PORT") > "$DEMO/race-$i.out" 2>&1 &
    pids+=($!)
  done
  wait "${pids[@]}"
  printf '%s acceptés : %s / 8%s\n' "$BOLD" "$(grep -l "envoyee" "$DEMO"/race-*.out | wc -l)" "$RESET"
  printf '%s refusés (ERROR 1) : %s / 8%s\n' "$BOLD" "$(grep -l "deja ce nom" "$DEMO"/race-*.out | wc -l)" "$RESET"
  OFFSET["$DEMO/server.log"]=$(wc -c < "$DEMO/server.log")   # 16 lignes de log : on les saute
}

# --- Préparation -------------------------------------------------------------

command -v ncat >/dev/null || { echo "ncat est nécessaire (paquet nmap-ncat)."; exit 1; }
if ncat -z localhost "$PORT" 2>/dev/null; then
  echo "Le port $PORT est déjà pris : arrêter l'autre serveur ou lancer avec DEMO_PORT=7001."
  exit 1
fi
if [[ ! -f "$JAR" ]]; then
  echo "Le jar n'existe pas, construction..."
  ./mvnw -q clean package -DskipTests || exit 1
fi

rm -rf "$DEMO"
mkdir -p "$DEMO/a" "$DEMO/b"
cp examples/images/forest.bmp examples/images/flowers.bmp "$DEMO/a/"
: > "$DEMO/server.log"; : > "$DEMO/a.out"; : > "$DEMO/b.out"
mkfifo "$DEMO/a.in" "$DEMO/b.in"

# --- Démo --------------------------------------------------------------------

[[ -n "$DEMO_FULL" ]] && title "L'aide"
extra "Une seule application, deux sous-commandes picocli : server et client." \
  "java -jar target/MC-serv.jar --help"

title "Un serveur, deux clients"
step "Le serveur écoute sur le port $PORT (option -p)." \
  "java -jar target/MC-serv.jar server -p $PORT > demo/server.log 2>&1 & SERVER_PID=\$!; sleep 1.5; server_log"
step "Deux clients se connectent ; chacun travaille dans son dossier (demo/a, demo/b)." \
  "(cd demo/a && exec java -jar ../../target/MC-serv.jar client -p $PORT < ../a.in > ../a.out 2>&1) & A_PID=\$!; exec 3>demo/a.in
(cd demo/b && exec java -jar ../../target/MC-serv.jar client -p $PORT < ../b.in > ../b.out 2>&1) & B_PID=\$!; exec 4>demo/b.in
sleep 1.5; peek"

title "Une banque partagée"
step "A envoie la forêt (960×640, 1,8 Mo)." \
  "A 'upload forest.bmp'" \
  demo/a/forest.bmp
step "B la voit tout de suite, sans se reconnecter." \
  "B 'list'"

title "Des versions transformées à la demande"
step "B demande la mosaïque d'une image qu'il n'a jamais envoyée : 32 lignes, 48 colonnes." \
  "B 'mosaic forest 32 48'" \
  demo/b/forest-mosaic.bmp
extra "Une autre grille, sans renvoyer l'image : l'original reste intact sur le serveur." \
  "B 'mosaic forest 8 12 forest-8x12.bmp'" \
  demo/b/forest-8x12.bmp
step "B découpe la forêt en 3 × 4 tuiles, chacune avec sa position." \
  "B 'split forest 3 4'; ls demo/b/forest-tiles/" \
  demo/b/forest-tiles/
if [[ -f "$MCCLI_JAR" ]]; then
  step "Même résultat que MC-cli (PW1), octet pour octet." \
    "java -jar \"$MCCLI_JAR\" mosaic demo/a/forest.bmp -r 32 -c 48 -o demo/mc-cli-mosaic.bmp >/dev/null && cmp demo/b/forest-mosaic.bmp demo/mc-cli-mosaic.bmp && echo 'identiques'"
fi
extra "A télécharge l'image d'origine : intacte." \
  "A 'download forest copie.bmp'; cmp demo/a/forest.bmp demo/a/copie.bmp && echo 'identique'"

title "Quand ça échoue"
step "Le nom est déjà pris : ERROR 1." \
  "B 'upload forest-mosaic.bmp forest'"
step "Plus de lignes que de pixels (640 de haut) : ERROR 7." \
  "B 'mosaic forest 700 4'"
step "Une image qui n'existe pas : ERROR 2." \
  "A 'remove unicorn'"
extra "Le client vérifie le nom avant d'envoyer (pas d'espace, / \\ ou .)." \
  "A 'upload flowers.bmp mes.fleurs'"
extra "Une commande que le client ne connaît pas." \
  "A 'foo'"
step "Après toutes ces erreurs, la connexion fonctionne toujours." \
  "A 'list'"

title "Le protocole à la main"
step "C'est du texte : on parle au serveur avec ncat, sans notre client." \
  "raw 'LIST\nHELLO\nMOSAIC forest 0 4\nDOWNLOAD unicorn\n'"
extra "Une taille de plus de 20 Mo : ERROR 5, et le serveur ferme la connexion." \
  "raw 'UPLOAD huge 20000001\nLIST\n'"

title "Plusieurs clients en même temps"
step "8 clients envoient en même temps une image sous le même nom : un seul gagne." \
  "race"
extra "Il n'y a qu'une image 'concurrent' dans la banque." \
  "B 'list'"

title "Fin"
step "A et B quittent ; le serveur libère leurs connexions." \
  "A 'quit'; B 'quit'; sleep 0.5; server_log"

echo "Les résultats sont dans demo/."
