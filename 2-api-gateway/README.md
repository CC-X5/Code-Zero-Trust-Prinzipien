# Ansatz 2: API Gateway Zentriert

Zentrale JWT-Validierung am Gateway, Header-Propagation an Backend-Services.

## Starten
```bash
docker compose up --build
```

## Testen
```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"password"}' | jq -r '.accessToken')
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/orders
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/inventory
curl http://localhost:8080/api/orders  # → 401
```
