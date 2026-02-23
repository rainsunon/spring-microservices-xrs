resource "kubernetes_namespace" "healthcommerce" {
  metadata {
    name = "healthcommerce"
    labels = {
      "istio-injection" = "enabled"
    }
  }
}

resource "kubernetes_namespace" "fargate" {
  for_each = toset(var.fargate_namespaces)
  metadata {
    name = each.key
  }
}

resource "helm_release" "istio_base" {
  name             = "istio-base"
  repository       = "https://istio-release.storage.googleapis.com/charts"
  chart            = "base"
  namespace        = "istio-system"
  create_namespace = true
}

resource "helm_release" "istiod" {
  name       = "istiod"
  repository = "https://istio-release.storage.googleapis.com/charts"
  chart      = "istiod"
  namespace  = "istio-system"

  depends_on = [helm_release.istio_base]
}

resource "helm_release" "istio_gateway" {
  name       = "istio-ingress"
  repository = "https://istio-release.storage.googleapis.com/charts"
  chart      = "gateway"
  namespace  = "istio-system"

  values = [file("${path.module}/helm-values/istio-gateway-values.yaml")]

  depends_on = [helm_release.istiod]
}

resource "helm_release" "healthcommerce" {
  name             = "healthcommerce"
  chart            = "${path.module}/../../deploy/helm/healthcommerce"
  namespace        = kubernetes_namespace.healthcommerce.metadata[0].name
  create_namespace = false

  values = [
    templatefile("${path.module}/helm-values/healthcommerce-values.tpl.yaml", {
      image_repos        = { for name, repo in aws_ecr_repository.service : name => repo.repository_url }
      image_tag          = var.image_tag
      image_tags         = var.image_tags
      image_pull_secrets = var.image_pull_secrets
      redis_endpoint     = var.enable_elasticache ? aws_elasticache_cluster.redis[0].cache_nodes[0].address : "redis"
      redis_port         = var.enable_elasticache ? aws_elasticache_cluster.redis[0].port : 6379
    })
  ]

  depends_on = [helm_release.istio_gateway, kubernetes_namespace.healthcommerce]
}
