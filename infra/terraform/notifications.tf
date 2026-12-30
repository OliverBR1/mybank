# The Lambda that e-mails both people of a transfer, and the table where it records what was sent.
variable "notifications_jar" {
  type    = string
  default = "/lambdas/notifications/target/notifications.jar"
}

locals {
  # Without the JAR, everything else is still created and the events wait in the queue.
  notifications_count = fileexists(var.notifications_jar) ? 1 : 0
}

check "notifications_jar" {
  assert {
    condition     = local.notifications_count == 1
    error_message = "The notifications Lambda was not created. Run './mvnw package' and start the stack again."
  }
}

resource "aws_dynamodb_table" "notifications_sent" {
  name         = "notifications-sent"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "id"

  attribute {
    name = "id"
    type = "S"
  }

  ttl {
    attribute_name = "expiresAt"
    enabled        = true
  }
}

resource "aws_iam_role" "notifications" {
  name = "notifications"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "lambda.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy_attachment" "notifications_queue" {
  role       = aws_iam_role.notifications.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSLambdaSQSQueueExecutionRole"
}

resource "aws_iam_role_policy" "notifications_sent" {
  name = "notifications-sent"
  role = aws_iam_role.notifications.name

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["dynamodb:GetItem", "dynamodb:PutItem"]
      Resource = aws_dynamodb_table.notifications_sent.arn
    }]
  })
}

resource "aws_lambda_function" "notifications" {
  count = local.notifications_count

  function_name    = "notifications"
  role             = aws_iam_role.notifications.arn
  runtime          = "java21"
  handler          = "com.techoliver.notifications.NotificationsLambda"
  filename         = var.notifications_jar
  source_code_hash = filebase64sha256(var.notifications_jar)
  memory_size      = 512
  timeout          = 30

  environment {
    variables = {
      AWS_ENDPOINT_URL         = var.aws_endpoint
      SENT_NOTIFICATIONS_TABLE = aws_dynamodb_table.notifications_sent.name
      SMTP_HOST                = "mailpit"
      SMTP_PORT                = "1025"
      MAIL_FROM                = "nao-responda@mybank.test"
    }
  }
}

resource "aws_lambda_event_source_mapping" "notifications" {
  count = local.notifications_count

  event_source_arn = aws_sqs_queue.notifications_transfer_completed.arn
  function_name    = aws_lambda_function.notifications[0].arn
  batch_size       = 5
  # Only the messages that failed go back to the queue, not the whole batch.
  function_response_types = ["ReportBatchItemFailures"]

  depends_on = [aws_iam_role_policy_attachment.notifications_queue]
}
