#!/usr/bin/env bash
set -euo pipefail

BOOK_ID="${1:-1}"
REQUESTS="${2:-50}"

# Vérifier que BOOK_ID est un nombre
if ! [[ "$BOOK_ID" =~ ^[0-9]+$ ]]; then
  echo "ERREUR: BOOK_ID doit être un nombre, pas '$BOOK_ID'"
  echo ""
  echo "Usage: $0 <BOOK_ID> <REQUESTS>"
  echo ""
  echo "Exemple:"
  echo "  1. Créer un livre:"
  echo "     curl -X POST http://localhost:8081/api/books \\"
  echo "       -H 'Content-Type: application/json' \\"
  echo "       -d '{\"title\":\"TP-Concurrency\",\"author\":\"Demo\",\"stock\":10}'"
  echo ""
  echo "  2. Récupérer l'ID:"
  echo "     curl -s http://localhost:8081/api/books"
  echo ""
  echo "  3. Utiliser l'ID réel dans le script:"
  echo "     $0 1 50"
  exit 1
fi

# On répartit sur 3 instances
PORTS=(8081 8083 8084)

echo "== Load test =="
echo "BookId=$BOOK_ID Requests=$REQUESTS"
echo "Ports=${PORTS[*]}"
echo

tmpdir="$(mktemp -d)"
success_file="$tmpdir/success.txt"
conflict_file="$tmpdir/conflict.txt"
other_file="$tmpdir/other.txt"

touch "$success_file" "$conflict_file" "$other_file"

run_one() {
  local i="$1"
  local port="${PORTS[$((i % 3))]}"
  local url="http://localhost:${port}/api/books/${BOOK_ID}/borrow"

  # -s: silent, -o: body in file, -w: status code
  local body_file="$tmpdir/body_$i.json"
  local status
  status="$(curl -s -o "$body_file" -w "%{http_code}" -X POST "$url" || true)"

  if [[ "$status" == "200" ]]; then
    echo "$port $status $(cat "$body_file")" >> "$success_file"
  elif [[ "$status" == "409" ]]; then
    echo "$port $status $(cat "$body_file")" >> "$conflict_file"
  else
    echo "$port $status $(cat "$body_file" 2>/dev/null || echo '')" >> "$other_file"
  fi
}

pids=()
for i in $(seq 1 "$REQUESTS"); do
  run_one "$i" &
  pids+=($!)
done

for p in "${pids[@]}"; do
  wait "$p"
done

echo "== Résultats =="
success_count=$(wc -l < "$success_file" | tr -d ' ')
conflict_count=$(wc -l < "$conflict_file" | tr -d ' ')
other_count=$(wc -l < "$other_file" | tr -d ' ')

echo "Success (200):  $success_count"
echo "Conflict (409): $conflict_count"
echo "Other:          $other_count"
echo

if [[ -s "$success_file" ]]; then
  echo "✅ Exemples de succès (premiers 3):"
  head -3 "$success_file" | while IFS= read -r line; do
    echo "   $line"
  done
  echo
fi

if [[ -s "$other_file" ]]; then
  echo "⚠️  Erreurs détectées (premiers exemples):"
  head -3 "$other_file" | while IFS= read -r line; do
    echo "   $line"
  done
  echo
fi

echo "Fichiers détails: $tmpdir"
echo " - success.txt  : appels OK"
echo " - conflict.txt : stock épuisé (normal)"
echo " - other.txt    : erreurs à diagnostiquer"

