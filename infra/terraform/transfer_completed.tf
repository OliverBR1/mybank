# accounts -> SNS -> SQS -> notifications (Lambda, see notifications.tf)
resource "aws_sns_topic" "transfer_completed" {
  name = "transfer-completed"
}

resource "aws_sqs_queue" "notifications_transfer_completed_dlq" {
  name                      = "notifications-transfer-completed-dlq"
  message_retention_seconds = 1209600 # 14 days, the maximum
}

resource "aws_sqs_queue" "notifications_transfer_completed" {
  name                       = "notifications-transfer-completed"
  visibility_timeout_seconds = 180 # AWS recommends six times the timeout of the Lambda

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.notifications_transfer_completed_dlq.arn
    maxReceiveCount     = 5
  })

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "sns.amazonaws.com" }
      Action    = "sqs:SendMessage"
      Resource  = "arn:aws:sqs:us-east-1:000000000000:notifications-transfer-completed"
      Condition = { ArnEquals = { "aws:SourceArn" = aws_sns_topic.transfer_completed.arn } }
    }]
  })
}

resource "aws_sns_topic_subscription" "notifications_transfer_completed" {
  topic_arn            = aws_sns_topic.transfer_completed.arn
  protocol             = "sqs"
  endpoint             = aws_sqs_queue.notifications_transfer_completed.arn
  raw_message_delivery = true
}
