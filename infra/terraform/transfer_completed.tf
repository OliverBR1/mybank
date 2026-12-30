# accounts -> SNS -> ... The queue will be created with the Lambda that reads it. Until then, the events reach nobody.
resource "aws_sns_topic" "transfer_completed" {
  name = "transfer-completed"
}
