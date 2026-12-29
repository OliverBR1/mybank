package com.techoliver.smoke;

import java.util.List;
import java.util.Map;

/** Logs each SQS message body. A body containing "FAIL" throws, to exercise retries and the DLQ. */
public class SmokeHandler {

    @SuppressWarnings("unchecked")
    public String handle(Map<String, Object> event) {
        var records = (List<Map<String, Object>>) event.get("Records");
        for (var message : records) {
            var body = (String) message.get("body");
            if (body.contains("FAIL")) {
                throw new IllegalStateException("rejected: " + body);
            }
            System.out.println("processed: " + body);
        }
        return "ok";
    }
}
