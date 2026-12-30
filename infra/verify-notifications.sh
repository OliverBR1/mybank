#!/bin/sh
# Announces a transfer twice in the local stack and checks that each person gets exactly one e-mail.
set -eu
cd "$(dirname "$0")/.."

run=$(date +%s)
# The agreed example, with a new event id and addresses that only this run uses.
event=$(sed -e "s/\(\"eventId\": \".*-\)[0-9a-f]*\"/\1$(printf '%012d' "$run")\"/" \
  -e "s/@mybank.test/-$run@mybank.test/" contracts/transfer-completed.json)

publish() {
  curl -sS --fail -o /dev/null http://localhost:4566/ \
    --data-urlencode "Action=Publish" \
    --data-urlencode "TopicArn=arn:aws:sns:us-east-1:000000000000:transfer-completed" \
    --data-urlencode "Message=$event" \
    --data-urlencode "MessageAttributes.entry.1.Name=correlationId" \
    --data-urlencode "MessageAttributes.entry.1.Value.DataType=String" \
    --data-urlencode "MessageAttributes.entry.1.Value.StringValue=verify-$run"
}

emails_to() {
  curl -sS --fail "http://localhost:8025/api/v1/search?query=to:$1-$run@mybank.test" |
    grep -o '"messages_count":[0-9]*' | cut -d: -f2
}

publish
attempts=0
until [ "$(emails_to maria)" = 1 ] && [ "$(emails_to joao)" = 1 ]; do
  attempts=$((attempts + 1))
  if [ "$attempts" -ge 60 ]; then
    echo "error: the e-mails did not arrive (maria: $(emails_to maria), joao: $(emails_to joao))" >&2
    exit 1
  fi
  sleep 1
done
echo "ok: both people were notified after ${attempts}s"

publish
sleep 5
if [ "$(emails_to maria)" != 1 ] || [ "$(emails_to joao)" != 1 ]; then
  echo "error: the repeated event sent more e-mails" >&2
  exit 1
fi
echo "ok: the repeated event sent nothing"
