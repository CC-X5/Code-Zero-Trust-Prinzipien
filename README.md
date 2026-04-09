# Zero Trust in containerisierten Microservice-Anwendungen

Implementierung und Vergleich von Architekturansaetzen nach NIST SP 800-207

## Vier Architekturansaetze

| Ansatz | Verzeichnis | Start-Kommando |
|---|---|---|
| 1. Service Mesh (Istio) | `1-service-mesh/` | `cd k8s && ./setup.sh` (braucht Minikube) |
| 2. API Gateway | `2-api-gateway/` | `docker compose up --build` |
| 3. Identity Provider (Keycloak) | `3-identity-provider/` | `docker compose up --build` |
| 4. ZTNA (Policy Engine) | `4-ztna/` | `docker compose up --build` |

## Voraussetzungen
- Java 21, Maven 3.9+, Docker + Docker Compose
- Ansatz 1 zusaetzlich: Minikube, kubectl, istioctl

## Technologie-Stack
- Java 21 + Spring Boot 3.2
- Spring Cloud Gateway (Ansatz 2)
- Keycloak 23 + OAuth2/OIDC (Ansatz 3)
- Istio Service Mesh (Ansatz 1)
- Docker + Docker Compose
