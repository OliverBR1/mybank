# Topics, queues and Lambdas used by the services. For now it is applied only to the local emulator.
terraform {
  required_version = "~> 1.17"

  # Kept inside the emulator, so the state disappears together with the resources when it restarts.
  backend "s3" {
    bucket     = "terraform-state"
    key        = "local.tfstate"
    region     = "us-east-1"
    access_key = "test"
    secret_key = "test"
    endpoints  = { s3 = "http://floci:4566" }

    use_path_style              = true
    skip_credentials_validation = true
    skip_metadata_api_check     = true
    skip_requesting_account_id  = true
    skip_region_validation      = true
  }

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
    dynamodb = var.aws_endpoint
    iam      = var.aws_endpoint
    lambda   = var.aws_endpoint
    sns      = var.aws_endpoint
    sqs      = var.aws_endpoint
  }
}
