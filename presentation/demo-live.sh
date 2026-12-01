#!/usr/bin/env bash
# Démo MC-serv « en direct » : ouvre 3 terminaux (serveur, client A, client B).
# Dans chaque terminal, Entrée tape la commande suivante et l'exécute dans le
# vrai programme (serveur, client ou ncat) ; rien n'est simulé.
#   Entrée = commande suivante   s = la passer   q = arrêter ce terminal
# La prochaine commande est rappelée dans le titre de la fenêtre.
#
# Usage, depuis n'importe où : ./presentation/demo-live.sh
#   DEMO_PORT=7001       autre port (défaut 7000)
#   DEMO_FONT_SIZE=16    taille de police des terminaux (défaut 15)
#   DEMO_NO_OPEN=1       ne pas ouvrir les images
#
# Ordre conseillé (une touche Entrée par ligne, dans la fenêtre indiquée) :
#   serveur : démarrer
#   A : se connecter          B : se connecter
#   A : upload forest.bmp     B : list
#   B : mosaic, split         (les images s'ouvrent)
#   B : upload (nom pris), mosaic 700 4 (grille invalide)
#   A : remove unicorn        B : list
#   A : quit, puis ncat : LIST, HELLO, MOSAIC forest 0 4
#   B : quit                  serveur : Ctrl+C

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEMO="$ROOT/demo"
PORT="${DEMO_PORT:-7000}"
TYPE_DELAY="${DEMO_TYPE_DELAY:-0.03}"
SELF="$ROOT/presentation/demo-live.sh"

BOLD=$'\e[1m'; DIM=$'\e[2m'; GREEN=$'\e[32m'; CYAN=$'\e[36m'; RESET=$'\e[0m'

# --- Moteur commun -------------------------------------------------------------

# Touches : le clavier du terminal (ou l'entrée standard pour les tests)
key() {
    if [[ -n "$DEMO_KEYS_FROM_STDIN" ]]; then read -r -s -n 1 KEY; else read -r -s -n 1 KEY < /dev/tty; fi
}

# Affiche le texte comme s'il était tapé
typeit() {
    local s=$1 i
    for ((i = 0; i < ${#s}; i++)); do printf '%s' "${s:i:1}"; sleep "$TYPE_DELAY"; done
    echo
}

# Attend Entrée ; renvoie 1 si l'étape est passée (s), quitte sur q
wait_enter() {
    printf '\e]0;%s · suivant : %s\a' "$TITLE" "$1"
    key
    case "$KEY" in
        q) printf '\n%s(arrêté)%s\n' "$DIM" "$RESET"; exit 0 ;;
        s) return 1 ;;
    esac
    return 0
}

open_later() {
    [[ -n "$DEMO_NO_OPEN" ]] && return
    ( sleep 0.8; xdg-open "$1" >/dev/null 2>&1 ) &
}

# Commande shell : invite "$ ", Entrée, la commande se tape puis s'exécute
shell_step() {
    printf '%s$%s ' "$GREEN" "$RESET"
    wait_enter "$1" || { echo; return 1; }
    typeit "$1"
}

# Lance un programme interactif dont l'entrée est alimentée ligne par ligne
start_session() {
    rm -f "$FIFO"; mkfifo "$FIFO"
    "$@" < "$FIFO" &
    SESSION_PID=$!
    exec 3> "$FIFO"
    sleep 1
}

# Envoie une ligne à la session (tapée à l'écran après l'invite du programme)
send() {
    local line=$1
    wait_enter "$line" || return 1
    typeit "$line"
    echo "$line" >&3
    sleep 0.6
}

end_session() {
    exec 3>&-
    wait "$SESSION_PID" 2>/dev/null
    rm -f "$FIFO"
}

finish() {
    printf '\e]0;%s · terminé\a' "$TITLE"
    printf '\n%s(fin de ce terminal, Entrée pour fermer)%s' "$DIM" "$RESET"
    key
}

# --- Les trois rôles ---------------------------------------------------------------

role_server() {
    TITLE="MC-serv · serveur"
    cd "$DEMO" || exit 1
    shell_step "java -jar MC-serv.jar server -p $PORT" || exit 0
    exec java -jar MC-serv.jar server -p "$PORT"
}

role_a() {
    TITLE="MC-serv · client A"; FIFO="$DEMO/a.fifo"
    cd "$DEMO/a" || exit 1
    if shell_step "java -jar ../MC-serv.jar client -p $PORT"; then
        start_session java -jar ../MC-serv.jar client -p "$PORT"
        send "upload forest.bmp"
        send "remove unicorn"
        send "quit"
        end_session
    fi
    echo
    if shell_step "ncat localhost $PORT"; then
        start_session ncat localhost "$PORT"
        send "LIST"
        send "HELLO"
        send "MOSAIC forest 0 4"
        end_session
    fi
    finish
}

role_b() {
    TITLE="MC-serv · client B"; FIFO="$DEMO/b.fifo"
    cd "$DEMO/b" || exit 1
    if shell_step "java -jar ../MC-serv.jar client -p $PORT"; then
        start_session java -jar ../MC-serv.jar client -p "$PORT"
        send "list"
        send "mosaic forest 32 48" && open_later forest-mosaic.bmp
        send "split forest 3 4" && open_later forest-tiles
        send "upload forest-mosaic.bmp forest"
        send "mosaic forest 700 4"
        send "list"
        send "quit"
        end_session
    fi
    finish
}

# --- Préparation et ouverture des terminaux -----------------------------------------

open_terminal() {
    local title=$1 role=$2
    local size="${DEMO_FONT_SIZE:-15}"
    if command -v alacritty >/dev/null; then
        alacritty -o "font.size=$size" --title "$title" -e bash "$SELF" "$role" >/dev/null 2>&1 &
    elif command -v konsole >/dev/null; then
        konsole --separate -p tabtitle="$title" -e bash "$SELF" "$role" >/dev/null 2>&1 &
    elif command -v gnome-terminal >/dev/null; then
        gnome-terminal --title="$title" -- bash "$SELF" "$role" &
    else
        echo "Aucun terminal trouvé (alacritty, konsole ou gnome-terminal)."; exit 1
    fi
}

prepare() {
    command -v ncat >/dev/null || { echo "ncat est nécessaire (paquet nmap-ncat)."; exit 1; }
    if ncat -z localhost "$PORT" 2>/dev/null; then
        echo "Le port $PORT est déjà pris : arrêter l'autre serveur ou lancer avec DEMO_PORT=7001."
        exit 1
    fi
    cd "$ROOT" || exit 1
    if [[ ! -f target/MC-serv.jar ]]; then
        echo "Construction du jar..."
        ./mvnw -q clean package -DskipTests || exit 1
    fi
    rm -rf "$DEMO"
    mkdir -p "$DEMO/a" "$DEMO/b"
    cp target/MC-serv.jar "$DEMO/"
    cp examples/images/forest.bmp "$DEMO/a/"
    echo "Prêt : demo/ préparé, port $PORT libre."
}

case "$1" in
    server) role_server ;;
    a) role_a ;;
    b) role_b ;;
    prepare) prepare ;;
    "")
        prepare
        open_terminal "MC-serv · serveur" server
        sleep 0.3
        open_terminal "MC-serv · client A" a
        sleep 0.3
        open_terminal "MC-serv · client B" b
        echo "3 terminaux ouverts : placez-les côte à côte (Meta + flèches), puis Entrée dans chacun."
        ;;
    *) echo "Usage : $0 [server|a|b|prepare]"; exit 1 ;;
esac
