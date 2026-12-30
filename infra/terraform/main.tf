# Topics and queues used by the services. For now it is applied only to the local emulator.
terraform {
  required_version = "~> 1.17"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.75"
    }
  }
}

variable "aws_endpoint" {
  type    = string
  default = "http://floci:4566"
}

provider "aws" {
  region     = "us-east-1"
  access_key = "test"
  secret_key = "test"

  skip_credentials_validation = true
  skip_metadata_api_check     = true
  skip_requesting_account_id  = true

  endpoints {
    sns = var.aws_endpoint
    sqs = var.aws_endpoint
  }
}
