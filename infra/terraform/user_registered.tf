# users -> SNS -> SQS -> accounts
resource "aws_sns_topic" "user_registered" {
  name = "user-registered"
}

resource "aws_sqs_queue" "accounts_user_registered_dlq" {
  name                      = "accounts-user-registered-dlq"
  message_retention_seconds = 1209600 # 14 days, the maximum
}

resource "aws_sqs_queue" "accounts_user_registered" {
  name                       = "accounts-user-registered"
  visibility_timeout_seconds = 30

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.accounts_user_registered_dlq.arn
    maxReceiveCount     = 5
  })

  # Inline rather than aws_sqs_queue_policy, which adds another 25 s of waiting.
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "sns.amazonaws.com" }
      Action    = "sqs:SendMessage"
      Resource  = "arn:aws:sqs:us-east-1:000000000000:accounts-user-registered"
      Condition = { ArnEquals = { "aws:SourceArn" = aws_sns_topic.user_registered.arn } }
    }]
  })
}

resource "aws_sns_topic_subscription" "accounts_user_registered" {
  topic_arn            = aws_sns_topic.user_registered.arn
  protocol             = "sqs"
  endpoint             = aws_sqs_queue.accounts_user_registered.arn
  raw_message_delivery = true
}
