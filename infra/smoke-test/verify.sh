#!/bin/bash
# Publishes one good and one bad message, then checks where each of them ended up.
set -euo pipefail

topic=$(aws sns list-topics --query "Topics[?ends_with(TopicArn, ':smoke')].TopicArn" --output text)
dlq=$(aws sqs get-queue-url --queue-name smoke-dlq --query QueueUrl --output text)
good="OK-$RANDOM$RANDOM"
bad="FAIL-$RANDOM$RANDOM"

aws sns publish --topic-arn "$topic" --message "$good" >/dev/null
aws sns publish --topic-arn "$topic" --message "$bad" >/dev/null
echo "published $good and $bad"

logs() {
  aws logs filter-log-events --log-group-name /aws/lambda/smoke --query 'events[].message' --output text 2>/dev/null || true
}

processed=no
dead=no
deadline=$((SECONDS + 75))
while ((SECONDS < deadline)) && [[ $processed == no || $dead == no ]]; do
  if [[ $processed == no ]] && grep -q "processed: $good" <<<"$(logs)"; then
    processed=yes
    echo "ok: the Lambda processed $good after ${SECONDS}s"
  fi
  if [[ $dead == no ]]; then
    body=$(aws sqs receive-message --queue-url "$dlq" --wait-time-seconds 1 --query 'Messages[0].Body' --output text)
    if [[ $body == "$bad" ]]; then
      dead=yes
      echo "ok: $bad reached the DLQ after ${SECONDS}s"
    elif [[ $body == "$good" ]]; then
      echo "error: $good was dead-lettered instead of processed" >&2
      exit 1
    fi
  fi
  sleep 1
done

if [[ $processed == no || $dead == no ]]; then
  echo "error: timed out (processed=$processed, dead-lettered=$dead). Lambda logs:" >&2
  logs >&2
  exit 1
fi
echo "smoke test passed"
