SHELL := /bin/bash

AWS_REGION ?= us-east-1
NAMESPACE ?= healthcommerce
SECRET_NAME ?= ecr-pull-secret
IMAGE_TAG ?= latest

TF_DIR := infrastructure/terraform
SCRIPTS_DIR := infrastructure/scripts

.PHONY: help tf-init tf-apply tf-plan build-push build-push-apply deploy-tag create-pull-secret kubeconfig

help:
	@echo "Targets:"
	@echo "  tf-init           Initialize Terraform"
	@echo "  tf-plan           Terraform plan"
	@echo "  tf-apply          Terraform apply"
	@echo "  build-push        Build and push images to ECR"
	@echo "  build-push-apply  Build/push images and apply Terraform with pull-secret check"
	@echo "  deploy-tag        Update Helm release with IMAGE_TAG"
	@echo "  create-pull-secret Create/update ECR image pull secret"
	@echo "  kubeconfig        Update kubeconfig for the EKS cluster"

tf-init:
	@cd $(TF_DIR) && terraform init

tf-plan:
	@cd $(TF_DIR) && terraform plan

tf-apply:
	@cd $(TF_DIR) && terraform apply

build-push:
	@AWS_REGION=$(AWS_REGION) IMAGE_TAG=$(IMAGE_TAG) \
	CHECK_PULL_SECRET=false \
	$(SCRIPTS_DIR)/build-and-push.sh

build-push-apply:
	@AWS_REGION=$(AWS_REGION) IMAGE_TAG=$(IMAGE_TAG) \
	CHECK_PULL_SECRET=true NAMESPACE=$(NAMESPACE) SECRET_NAME=$(SECRET_NAME) \
	APPLY_TERRAFORM=true \
	$(SCRIPTS_DIR)/build-and-push.sh

deploy-tag:
	@IMAGE_TAG=$(IMAGE_TAG) \
	CHECK_PULL_SECRET=true NAMESPACE=$(NAMESPACE) SECRET_NAME=$(SECRET_NAME) \
	$(SCRIPTS_DIR)/deploy-with-tag.sh $(IMAGE_TAG)

create-pull-secret:
	@AWS_REGION=$(AWS_REGION) NAMESPACE=$(NAMESPACE) SECRET_NAME=$(SECRET_NAME) \
	$(SCRIPTS_DIR)/create-pull-secret.sh

kubeconfig:
	@aws eks update-kubeconfig --region $(AWS_REGION) --name healthcommerce-eks
