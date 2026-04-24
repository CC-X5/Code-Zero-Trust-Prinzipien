#!/usr/bin/env bash

# ── Farben ──────────────────────────────────────────────────
RED='\033[0;31m'; GREEN='\033[0;32m'; YELLOW='\033[1;33m'
BLUE='\033[0;34m'; CYAN='\033[0;36m'; WHITE='\033[1;37m'
GRAY='\033[0;90m'; BOLD='\033[1m'; RESET='\033[0m'

BASE="$(cd "$(dirname "$0")" && pwd)"

# ── Helper ──────────────────────────────────────────────────
pause() {
  echo -e "\n${GRAY}──────────────────────────────────────────${RESET}"
  echo -e "${GRAY}  [ENTER] Weiter   [q] Beenden${RESET}"
  echo -e "${GRAY}──────────────────────────────────────────${RESET}"
  read -r -n 1 input
  echo ""
  [[ "$input" == "q" || "$input" == "Q" ]] && echo -e "${YELLOW}Demo beendet.${RESET}" && exit 0
}

header() {
  clear
  echo -e "${BLUE}╔══════════════════════════════════════════════════════╗${RESET}"
  echo -e "${BLUE}║${WHITE}      Zero Trust Architektur  –  Live Demo            ${BLUE}║${RESET}"
  echo -e "${BLUE}╚══════════════════════════════════════════════════════╝${RESET}"
  echo ""
}

step() {
  echo -e "\n${CYAN}▶  $1${RESET}"
}

info() {
  echo -e "${GRAY}   $1${RESET}"
}

run_curl() {
  local label="$1"; shift
  echo -e "\n${YELLOW}$ ${GRAY}$*${RESET}"
  echo -e "${BOLD}$label${RESET}"
  result=$(curl -s -w "\n__STATUS__%{http_code}" "$@")
  status=$(echo "$result" | grep "__STATUS__" | sed 's/__STATUS__//')
  body=$(echo "$result" | sed '/__STATUS__/d')

  if [[ "$status" -ge 200 && "$status" -lt 300 ]]; then
    echo -e "${GREEN}HTTP $status ✓${RESET}"
    echo -e "${GREEN}$body${RESET}" | head -30
  elif [[ "$status" -eq 401 ]]; then
    echo -e "${RED}HTTP $status – Nicht authentifiziert${RESET}"
    echo -e "${RED}$body${RESET}"
  elif [[ "$status" -eq 403 ]]; then
    echo -e "${RED}HTTP $status – Zugriff verweigert (403 Forbidden)${RESET}"
    echo -e "${RED}$body${RESET}"
  else
    echo -e "${RED}HTTP $status${RESET}"
    echo -e "${RED}$body${RESET}"
  fi
}

wait_for() {
  local url="$1"
  echo -ne "${GRAY}   Warte auf $url ${RESET}"
  until curl -sf "$url" > /dev/null 2>&1; do
    echo -ne "."
    sleep 2
  done
  echo -e " ${GREEN}✓${RESET}"
}

stop_all() {
  for dir in "2-api-gateway" "3-identity-provider" "4-ztna"; do
    if [ -f "$BASE/$dir/docker-compose.yml" ]; then
      docker compose -f "$BASE/$dir/docker-compose.yml" down --remove-orphans > /dev/null 2>&1
    fi
  done
}

# ════════════════════════════════════════════════════════════
#  INTRO
# ════════════════════════════════════════════════════════════
header
echo -e "${WHITE}  Forschungsfrage:${RESET}"
echo -e "  Gleiche Business-Logik (Bestellsystem) — vier verschiedene"
echo -e "  Sicherheitsebenen. Welche ist die richtige für Zero Trust?"
echo ""
echo -e "  ${BOLD}Ansatz 2:${RESET} API Gateway   ${GRAY}(Spring Cloud Gateway + JWT)${RESET}"
echo -e "  ${BOLD}Ansatz 3:${RESET} Identity Provider ${GRAY}(Keycloak + OAuth2/OIDC)${RESET}"
echo -e "  ${BOLD}Ansatz 4:${RESET} ZTNA          ${GRAY}(Kontextbasierte Policy Engine)${RESET}"
pause

# ════════════════════════════════════════════════════════════
#  ANSATZ 2: API GATEWAY
# ════════════════════════════════════════════════════════════
header
echo -e "${BLUE}┌─────────────────────────────────────────────────────┐${RESET}"
echo -e "${BLUE}│  ANSATZ 2 – API Gateway (JWT + Spring Cloud Gateway)│${RESET}"
echo -e "${BLUE}└─────────────────────────────────────────────────────┘${RESET}"
echo ""
echo -e "  ${WHITE}Kernprinzip:${RESET} Zentraler Policy Enforcement Point (PEP)."
echo -e "  Das Gateway prüft JEDEN Request. Ohne Token → kommt niemand durch."
pause

step "Services starten..."
stop_all
docker compose -f "$BASE/2-api-gateway/docker-compose.yml" up -d > /dev/null 2>&1
wait_for "http://localhost:8080/actuator/health"
pause

step "Szenario 1 — Zugriff OHNE Token:"
run_curl "Erwartung: 401 Unauthorized" \
  http://localhost:8080/api/orders
info "Zero Trust Prinzip P3: Jeder Request wird verifiziert — kein implizites Vertrauen."
pause

step "Szenario 2 — Login und Token holen:"
echo -e "\n${YELLOW}$ ${GRAY}curl -X POST http://localhost:8080/api/auth/login -d '{\"username\":\"admin\",\"password\":\"password\"}'${RESET}"
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"password"}' \
  | grep -o '"accessToken":"[^"]*"' | sed 's/"accessToken":"//;s/"//')
if [ -n "$TOKEN" ]; then
  echo -e "${GREEN}HTTP 200 ✓${RESET}"
  echo -e "${GREEN}accessToken: ${TOKEN:0:50}...${RESET}"
  echo -e "${GREEN}expiresIn:   900 Sekunden (15 Minuten)${RESET}"
  echo -e "${GREEN}tokenType:   Bearer${RESET}"
  info "JWT enthält: sub=admin, roles=[ROLE_USER, ROLE_ADMIN], iss=zero-trust-auth-service"
  info "Zero Trust Prinzip: Kurze Token-Lifetime (15 Min) → Kontinuierliche Re-Authentifizierung"
else
  echo -e "${RED}Login fehlgeschlagen — Service gestartet?${RESET}"
fi
pause

step "Szenario 3 — Bestellungen abrufen (JWT + ROLE_USER):"
run_curl "Erwartung: 200 OK — Daten gefiltert nach User" \
  -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/orders
info "Gateway liest X-User-Id und X-User-Roles aus dem Token und propagiert sie als Header."
pause

step "Szenario 4 — Inventar abrufen (JWT + ROLE_ADMIN erforderlich):"
run_curl "Erwartung: 200 OK — admin hat ROLE_ADMIN" \
  -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/inventory
info "GatewayRouteConfig: /api/inventory → nur mit ROLE_ADMIN erreichbar."
pause

step "Szenario 5 — Inventar ohne ADMIN-Rolle (user1):"
TOKEN_USER=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"user1","password":"password"}' \
  | grep -o '"accessToken":"[^"]*"' | sed 's/"accessToken":"//;s/"//')
run_curl "Erwartung: 403 Forbidden — user1 hat nur ROLE_USER" \
  -H "Authorization: Bearer $TOKEN_USER" \
  http://localhost:8080/api/inventory
info "Least Privilege: user1 sieht nur was er braucht — kein Inventar."
pause

echo -e "\n${YELLOW}  → Ansatz 2 wird gestoppt...${RESET}"
docker compose -f "$BASE/2-api-gateway/docker-compose.yml" down > /dev/null 2>&1

# ════════════════════════════════════════════════════════════
#  ANSATZ 3: IDENTITY PROVIDER
# ════════════════════════════════════════════════════════════
header
echo -e "${BLUE}┌─────────────────────────────────────────────────────┐${RESET}"
echo -e "${BLUE}│  ANSATZ 3 – Identity Provider (Keycloak + OIDC)     │${RESET}"
echo -e "${BLUE}└─────────────────────────────────────────────────────┘${RESET}"
echo ""
echo -e "  ${WHITE}Kernprinzip:${RESET} Kein zentrales Gateway. Jeder Service"
echo -e "  validiert Tokens SELBST gegen den Keycloak JWKS-Endpoint."
echo -e "  Kein Single Point of Failure. Standard-Protokoll: OAuth2/OIDC."
pause

step "Services starten (Keycloak + PostgreSQL + 2 Services)..."
docker compose -f "$BASE/3-identity-provider/docker-compose.yml" up -d > /dev/null 2>&1
wait_for "http://localhost:8080/realms/zero-trust/.well-known/openid-configuration"
echo -e "  ${GREEN}Keycloak Admin UI:${RESET} ${CYAN}http://localhost:8080${RESET} ${GRAY}(admin / admin)${RESET}"
pause

step "Unterschied zu Ansatz 2 — Token-Ausstellung:"
echo ""
echo -e "  ${GRAY}Ansatz 2:${RESET} Token kommt vom eigenen Auth-Service (HS256)"
echo -e "  ${WHITE}Ansatz 3:${RESET} Token kommt von Keycloak (RS256 — asymmetrisch)"
echo ""
echo -e "  ${GRAY}Validierung Ansatz 2:${RESET} Gateway prüft mit SharedSecret"
echo -e "  ${WHITE}Validierung Ansatz 3:${RESET} Jeder Service holt Public Key von Keycloak JWKS"
echo ""
info "Vorteil: Kein geteiltes Secret. Public Key kann öffentlich verteilt werden."
pause

step "Szenario 1 — Token von Keycloak holen (admin):"
echo -e "\n${YELLOW}$ ${GRAY}curl -X POST http://localhost:8080/realms/zero-trust/protocol/openid-connect/token${RESET}"
TOKEN_ADMIN=$(curl -s -X POST \
  "http://localhost:8080/realms/zero-trust/protocol/openid-connect/token" \
  -d "client_id=zero-trust-app&username=admin&password=password&grant_type=password" \
  | grep -o '"access_token":"[^"]*"' | sed 's/"access_token":"//;s/"//')
if [ -n "$TOKEN_ADMIN" ]; then
  echo -e "${GREEN}HTTP 200 ✓ — Token von Keycloak erhalten (RSA-signiert)${RESET}"
  echo -e "${GREEN}${TOKEN_ADMIN:0:60}...${RESET}"
else
  echo -e "${RED}Login fehlgeschlagen${RESET}"
fi
pause

step "Szenario 2 — Order-Service direkt ansprechen (kein Gateway!):"
run_curl "Erwartung: 200 OK — Service validiert Token selbst" \
  -H "Authorization: Bearer $TOKEN_ADMIN" \
  http://localhost:8082/api/orders
info "Kein Gateway dazwischen. OrderService hat eigene SecurityFilterChain + Keycloak JWKS."
pause

step "Szenario 3 — Inventory-Service (nur ADMIN):"
run_curl "Erwartung: 200 OK — admin hat ADMIN-Rolle in Keycloak" \
  -H "Authorization: Bearer $TOKEN_ADMIN" \
  http://localhost:8083/api/inventory
pause

step "Szenario 4 — user1 hat keine ADMIN-Rolle:"
TOKEN_USER=$(curl -s -X POST \
  "http://localhost:8080/realms/zero-trust/protocol/openid-connect/token" \
  -d "client_id=zero-trust-app&username=user1&password=password&grant_type=password" \
  | grep -o '"access_token":"[^"]*"' | sed 's/"access_token":"//;s/"//')
run_curl "Erwartung: 403 Forbidden — Methodenebene @PreAuthorize" \
  -H "Authorization: Bearer $TOKEN_USER" \
  http://localhost:8083/api/inventory
info "Autorisierung auf Methoden-Ebene: @PreAuthorize(\"hasRole('ADMIN')\") — nicht auf Route-Ebene."
pause

echo -e "\n${YELLOW}  → Ansatz 3 wird gestoppt...${RESET}"
docker compose -f "$BASE/3-identity-provider/docker-compose.yml" down > /dev/null 2>&1

# ════════════════════════════════════════════════════════════
#  ANSATZ 4: ZTNA
# ════════════════════════════════════════════════════════════
header
echo -e "${BLUE}┌─────────────────────────────────────────────────────┐${RESET}"
echo -e "${BLUE}│  ANSATZ 4 – ZTNA (Kontextbasierte Policy Engine)    │${RESET}"
echo -e "${BLUE}└─────────────────────────────────────────────────────┘${RESET}"
echo ""
echo -e "  ${WHITE}Kernprinzip:${RESET} Zugriff ist nicht binär (ja/nein)."
echo -e "  Die Policy Engine berechnet einen ${BOLD}Risk Score 0–100${RESET}"
echo -e "  basierend auf Gerät, Netzwerk, Geografie und Zeitpunkt."
pause

step "Services starten..."
docker compose -f "$BASE/4-ztna/docker-compose.yml" up -d > /dev/null 2>&1
wait_for "http://localhost:8082/api/orders"
pause

step "Risk Score Faktoren:"
echo ""
printf "  ${CYAN}%-35s${RESET} ${RED}%s${RESET}\n" "Unbekanntes Gerät (kein X-Device-Id)" "+25 Punkte"
printf "  ${CYAN}%-35s${RESET} ${RED}%s${RESET}\n" "Unmanaged Device" "+25 Punkte"
printf "  ${CYAN}%-35s${RESET} ${YELLOW}%s${RESET}\n" "Externes Netzwerk" "+20 Punkte"
printf "  ${CYAN}%-35s${RESET} ${RED}%s${RESET}\n" "Blockiertes Land (XX, YY)" "+40 → DENY"
printf "  ${CYAN}%-35s${RESET} ${YELLOW}%s${RESET}\n" "Außerhalb Geschäftszeiten" "+10 Punkte"
printf "  ${CYAN}%-35s${RESET} ${YELLOW}%s${RESET}\n" "Wochenende" "+5 Punkte"
echo ""
echo -e "  ${GRAY}Score ≥ 70 → MFA_REQUIRED | Blockiertes Land → DENY${RESET}"
pause

step "Szenario 1 — Normaler Zugriff:"
run_curl "Risk Score im Response sichtbar" \
  http://localhost:8082/api/orders
info "policyDecision zeigt ALLOW oder ALLOW_RESTRICTED — abhängig vom Score."
pause

step "Szenario 2 — Unmanaged Device (X-Device-Managed: false):"
run_curl "Erwartung: erhöhter Risk Score" \
  -H "X-Device-Managed: false" \
  http://localhost:8082/api/orders
pause

step "Szenario 3 — Blockiertes Land (X-Geo-Country: XX) → DENY:"
echo -e "\n${YELLOW}$ ${GRAY}curl -H \"X-Geo-Country: XX\" http://localhost:8082/api/orders${RESET}"
result=$(curl -s -w "\n__STATUS__%{http_code}" -H "X-Geo-Country: XX" http://localhost:8082/api/orders)
status=$(echo "$result" | grep "__STATUS__" | sed 's/__STATUS__//')
body=$(echo "$result" | sed '/__STATUS__/d')
echo -e "${RED}HTTP $status – ZUGRIFF VERWEIGERT${RESET}"
echo -e "${RED}$body${RESET}"
info "Hartes Deny: Unabhängig von Identität oder Rolle. Kontext entscheidet."
pause

step "Szenario 4 — Kombination: Unmanaged + Externes Netz:"
run_curl "Mehrere Faktoren addieren sich" \
  -H "X-Device-Managed: false" \
  -H "X-Network-Type: public" \
  http://localhost:8082/api/orders
pause

echo -e "\n${YELLOW}  → Ansatz 4 wird gestoppt...${RESET}"
docker compose -f "$BASE/4-ztna/docker-compose.yml" down > /dev/null 2>&1

# ════════════════════════════════════════════════════════════
#  ABSCHLUSS
# ════════════════════════════════════════════════════════════
header
echo -e "${WHITE}  Zusammenfassung — Vergleich der 3 Ansätze${RESET}"
echo ""
printf "  ${BOLD}%-18s %-20s %-20s %s${RESET}\n" "Ansatz" "Ebene" "Stärke" "Schwäche"
echo -e "  ${GRAY}──────────────────────────────────────────────────────────────${RESET}"
printf "  %-18s %-20s %-20s %s\n" "② API Gateway" "Netzwerk (zentral)" "Ein PEP, einfach" "Single Point of Failure"
printf "  %-18s %-20s %-20s %s\n" "③ Identity Provider" "App (dezentral)" "Kein SPoF, Standards" "Jeder Service validiert"
printf "  %-18s %-20s %-20s %s\n" "④ ZTNA" "Kontext" "Dynamisch, risikobasiert" "Komplexere Logik"
echo ""
echo -e "  ${GRAY}Alle Ansätze zeigen dieselbe Business-Logik — unterschiedliche Sicherheitsebenen.${RESET}"
echo ""
echo -e "${GREEN}  Demo abgeschlossen.${RESET}"
echo ""
