# Ansatz 4: Zero Trust Network Architecture (ZTNA)

Kontextbasierte Policy Engine mit Risk Score Berechnung.

## Starten
```bash
docker compose up --build
```

## Testen
```bash
# Normaler Zugriff (niedriger Risk Score)
curl http://localhost:8082/api/orders

# Zugriff mit verdaechtigen Headern (hoher Risk Score)
curl -H "X-Device-Managed: false" \
     -H "X-Geo-Country: XX" \
     http://localhost:8082/api/orders  # → 403 DENY

# Zugriff ausserhalb Geschaeftszeiten → erhoehter Risk Score
```

## Risk Score Faktoren
| Faktor | Punkte |
|---|---|
| Unbekanntes Geraet | +25 |
| Keine Device-ID | +15 |
| Nicht-vertrauenswuerdiges Netzwerk | +20 |
| Blockiertes Land | +40 |
| Ausserhalb Geschaeftszeiten | +10 |
| Wochenende | +5 |

Score >= 70 → MFA erforderlich, blockiertes Land → DENY
