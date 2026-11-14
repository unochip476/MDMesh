#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

if [[ $# -ne 1 ]]; then
  echo "Uso: $0 /percorso/compose.yml" >&2
  exit 2
fi

COMPOSE="$(realpath "$1")"
[[ -f "$COMPOSE" ]] || {
  echo "File Compose inesistente: $COMPOSE" >&2
  exit 1
}

DC=(docker compose -f "$COMPOSE")

# Identifica esclusivamente il PostgreSQL del Compose selezionato.
project="$("${DC[@]}" config --format json |
  python3 -c 'import json,sys; print(json.load(sys.stdin)["name"])')"

pg_id="$("${DC[@]}" ps -q --status running postgres)"

[[ -n "$pg_id" ]] || {
  echo "PostgreSQL non avviato nel progetto $project" >&2
  exit 1
}

actual_project="$(docker inspect \
  --format '{{index .Config.Labels "com.docker.compose.project"}}' \
  "$pg_id")"

actual_service="$(docker inspect \
  --format '{{index .Config.Labels "com.docker.compose.service"}}' \
  "$pg_id")"

[[ "$actual_project" == "$project" &&
   "$actual_service" == "postgres" ]] || {
  echo "Identità del container non corrispondente: operazione rifiutata" >&2
  exit 1
}

# Usa i parametri PostgreSQL del container selezionato.
# Non legge né stampa le credenziali.
PSQL=(docker exec -i "$pg_id" sh -c \
  'exec psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" "$@"' sh)

source "$ROOT/install/lib/db.sh"

state="$(mdm_db_state)"
echo "Progetto: $project"
echo "Stato database: $state"

case "$state" in
  fresh)
    [[ -t 0 ]] || {
      echo "Serve un terminale interattivo per la password iniziale" >&2
      exit 1
    }

    read -r -s -p "Password iniziale admin: " password
    echo
    read -r -s -p "Conferma password: " confirm
    echo

    if [[ "$password" != "$confirm" ||
          ${#password} -lt 12 ]]; then
      echo "Password non coincidenti o inferiore a 12 caratteri" >&2
      exit 1
    fi
    unset confirm

    mdm_seed \
      "admin@localhost" \
      "$ROOT/install/sql/hmdm_init.en.sql" \
      "$password" \
      "$(openssl rand -hex 16)"

    unset password

    mdm_post_seed "$ROOT/install/sql/post_seed.sql"

    echo "Inizializzazione completata."
    echo "Utente: admin"
    echo "Al primo accesso verrà richiesto il cambio password."
    ;;

  seeded)
    echo "Database già inizializzato: nessun utente modificato."
    mdm_post_seed "$ROOT/install/sql/post_seed.sql"
    echo "Verifiche post-inizializzazione completate."
    ;;

  inconsistent|unavailable)
    echo "Database non inizializzabile automaticamente: $state" >&2
    exit 1
    ;;

  *)
    echo "Stato sconosciuto: $state" >&2
    exit 1
    ;;
esac
