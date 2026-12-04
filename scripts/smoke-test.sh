#!/usr/bin/env bash
# End-to-end check against the running docker compose stack. Needs curl and jq.
set -euo pipefail

ORDERS=${ORDERS_URL:-http://localhost:8081}
INVENTORY=${INVENTORY_URL:-http://localhost:8082}

wait_for() {
  for _ in $(seq 1 60); do
    if curl -fs "$1/actuator/health" | grep -q '"UP"'; then return 0; fi
    sleep 2
  done
  echo "Timed out waiting for $1" >&2; exit 1
}

token() {
  curl -fs -X POST "$ORDERS/api/auth/token" -H 'Content-Type: application/json' \
    -d "{\"username\":\"$1\",\"password\":\"$2\"}" | jq -r .accessToken
}

await_status() { # order-id expected-status token
  for _ in $(seq 1 30); do
    status=$(curl -fs "$ORDERS/api/orders/$1" -H "Authorization: Bearer $3" | jq -r .status)
    if [ "$status" = "$2" ]; then return 0; fi
    sleep 1
  done
  echo "Order $1 is $status, expected $2" >&2; exit 1
}

echo "Waiting for services..."
wait_for "$ORDERS"; wait_for "$INVENTORY"

ALICE=$(token alice customer123)
ADMIN=$(token admin admin123)
before=$(curl -fs "$INVENTORY/api/products/KB-001" | jq .availableQuantity)

echo "1. Order that inventory can fill -> CONFIRMED"
id=$(curl -fs -X POST "$ORDERS/api/orders" -H "Authorization: Bearer $ALICE" -H 'Content-Type: application/json' \
  -d '{"lines":[{"sku":"KB-001","quantity":2}]}' | jq -r .id)
await_status "$id" CONFIRMED "$ALICE"
total=$(curl -fs "$ORDERS/api/orders/$id" -H "Authorization: Bearer $ALICE" | jq -r .totalAmount)
[ "$total" = "179.98" ] || { echo "Unexpected total $total" >&2; exit 1; }
after=$(curl -fs "$INVENTORY/api/products/KB-001" | jq .availableQuantity)
[ "$after" -eq $((before - 2)) ] || { echo "Stock went $before -> $after" >&2; exit 1; }

echo "2. Order larger than stock -> REJECTED, stock untouched"
id=$(curl -fs -X POST "$ORDERS/api/orders" -H "Authorization: Bearer $ALICE" -H 'Content-Type: application/json' \
  -d '{"lines":[{"sku":"KB-001","quantity":1},{"sku":"MN-003","quantity":999}]}' | jq -r .id)
await_status "$id" REJECTED "$ALICE"
[ "$(curl -fs "$INVENTORY/api/products/KB-001" | jq .availableQuantity)" -eq "$after" ]

echo "3. Customers cannot change the catalog; admins can"
code=$(curl -s -o /dev/null -w '%{http_code}' -X PATCH "$INVENTORY/api/products/KB-001/stock" \
  -H "Authorization: Bearer $ALICE" -H 'Content-Type: application/json' -d '{"delta":5}')
[ "$code" = "403" ] || { echo "Expected 403, got $code" >&2; exit 1; }
curl -fs -X PATCH "$INVENTORY/api/products/KB-001/stock" \
  -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' -d '{"delta":5}' > /dev/null

echo "All smoke tests passed."
