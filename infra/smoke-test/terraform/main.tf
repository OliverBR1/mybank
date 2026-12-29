# Throwaway resources that prove the emulator supports the event flow MyBank needs:
# SNS -> SQS -> Lambda, with failed messages moving to a DLQ.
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

variable "lambda_jar" {
  type    = string
  default = "/lambda/smoke-lambda.jar"
}

provider "aws" {
  region     = "us-east-1"
  access_key = "test"
  secret_key = "test"

  skip_credentials_validation = true
  skip_metadata_api_check     = true
  skip_requesting_account_id  = true

  endpoints {
    iam    = var.aws_endpoint
    lambda = var.aws_endpoint
    sns    = var.aws_endpoint
    sqs    = var.aws_endpoint
  }
}

resource "aws_sns_topic" "smoke" {
  name = "smoke"
}

resource "aws_sqs_queue" "dlq" {
  name = "smoke-dlq"
}

resource "aws_sqs_queue" "smoke" {
  name                       = "smoke"
  visibility_timeout_seconds = 10

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.dlq.arn
    maxReceiveCount     = 2 # Kept low so the test is quick. The real queues use 5.
  })

  # Inline rather than aws_sqs_queue_policy, which adds another 25 s of waiting.
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "sns.amazonaws.com" }
      Action    = "sqs:SendMessage"
      Resource  = "arn:aws:sqs:us-east-1:000000000000:smoke"
      Condition = { ArnEquals = { "aws:SourceArn" = aws_sns_topic.smoke.arn } }
    }]
  })
}

resource "aws_sns_topic_subscription" "smoke" {
  topic_arn            = aws_sns_topic.smoke.arn
  protocol             = "sqs"
  endpoint             = aws_sqs_queue.smoke.arn
  raw_message_delivery = true
}

resource "aws_iam_role" "lambda" {
  name = "smoke-lambda"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "lambda.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy_attachment" "lambda" {
  role       = aws_iam_role.lambda.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSLambdaSQSQueueExecutionRole"
}

resource "aws_lambda_function" "smoke" {
  function_name    = "smoke"
  role             = aws_iam_role.lambda.arn
  runtime          = "java21"
  handler          = "com.techoliver.smoke.SmokeHandler::handle"
  filename         = var.lambda_jar
  source_code_hash = filebase64sha256(var.lambda_jar)
  memory_size      = 512
  timeout          = 10
}

resource "aws_lambda_event_source_mapping" "smoke" {
  event_source_arn = aws_sqs_queue.smoke.arn
  function_name    = aws_lambda_function.smoke.arn
  batch_size       = 1

  depends_on = [aws_iam_role_policy_attachment.lambda]
}
