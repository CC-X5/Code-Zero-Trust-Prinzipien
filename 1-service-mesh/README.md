# Ansatz 1: Service Mesh (Istio)

Sicherheitslogik liegt **komplett in der Infrastruktur** — kein Security-Code in der Anwendung.

## Voraussetzungen
- Minikube + kubectl + istioctl

## Starten
```bash
cd k8s && ./setup.sh
```

## Ohne Kubernetes (nur Business-Logik testen)
```bash
docker compose up --build
curl http://localhost:8082/api/orders
```

## Zero Trust Features
- **Automatisches mTLS** zwischen allen Services (PeerAuthentication: STRICT)
- **AuthorizationPolicy**: Nur erlaubte Service-Identitaeten duerfen kommunizieren
- **SPIFFE-Identitaeten**: cluster.local/ns/zero-trust-demo/sa/order-service
- **Kein Security-Code** in der Anwendung
