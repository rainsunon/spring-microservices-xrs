# HealthCommerce Helm Chart

This chart deploys all services, creates ConfigMaps, and exposes `api-gateway` through Istio.

## Values
- `services`: list of services with images, ports, and config
- `istio.enabled`: set `true` to create the Gateway and VirtualService

## Example
See `infrastructure/terraform/helm-values/healthcommerce-values.yaml` for a working values file.

