# Ansatz 3: Identity Provider Zentriert (Keycloak)

Jeder Service validiert Tokens eigenstaendig gegen den Keycloak JWKS-Endpoint.

## Starten
```bash
docker compose up --build
# Warten bis Keycloak bereit ist (~30 Sek)
```

## Testen
```bash
# Token von Keycloak holen
TOKEN=$(curl -s -X POST http://localhost:8080/realms/zero-trust/protocol/openid-connect/token \
  -d "client_id=zero-trust-app" \
  -d "username=admin" \
  -d "password=password" \
  -d "grant_type=password" | jq -r '.access_token')

# Orders (USER + ADMIN)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/orders

# Inventar (nur ADMIN)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8083/api/inventory

# Als normaler User (kein ADMIN → 403 auf Inventar)
TOKEN_USER=$(curl -s -X POST http://localhost:8080/realms/zero-trust/protocol/openid-connect/token \
  -d "client_id=zero-trust-app" -d "username=user1" -d "password=password" \
  -d "grant_type=password" | jq -r '.access_token')
curl -H "Authorization: Bearer $TOKEN_USER" http://localhost:8083/api/inventory  # → 403
```

## Keycloak Admin UI
http://localhost:8080 (admin / admin)
