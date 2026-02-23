aws_region   = "us-east-1"
cluster_name = "healthcommerce-eks"
eks_version  = "1.29"

node_instance_types = ["t3.medium"]
node_min_size       = 2
node_max_size       = 5
node_desired_size   = 3

fargate_namespaces = ["fargate"]

image_tag               = "latest"
ecr_image_retention_count = 30

image_tags = {}

image_pull_secrets = []

enable_elasticache = false
redis_node_type = "cache.t3.micro"
redis_num_cache_nodes = 1
