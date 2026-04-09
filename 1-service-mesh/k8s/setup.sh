#!/bin/bash
echo "=== Zero Trust Service Mesh Setup ==="
echo "Voraussetzungen: minikube, kubectl, istioctl"

# 1. Minikube starten
minikube start --memory=4096 --cpus=2

# 2. Istio installieren
istioctl install --set profile=demo -y

# 3. Namespace + Istio Injection
kubectl apply -f namespace.yaml

# 4. Docker Images bauen (in Minikube)
eval $(minikube docker-env)
cd ../order-service && docker build -t zero-trust/order-service:latest .
cd ../inventory-service && docker build -t zero-trust/inventory-service:latest .
cd ../k8s

# 5. Deployments
kubectl apply -f deployments.yaml

# 6. Istio Security (mTLS + AuthorizationPolicies)
kubectl apply -f istio-security.yaml

echo "=== Fertig! ==="
echo "kubectl get pods -n zero-trust-demo"
echo "kubectl port-forward -n zero-trust-demo svc/order-service 8082:8082"
