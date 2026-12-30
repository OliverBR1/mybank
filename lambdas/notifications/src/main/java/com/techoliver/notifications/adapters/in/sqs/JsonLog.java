package com.techoliver.notifications.adapters.in.sqs;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Writes one JSON object per line, with the same fields as the logs of the services. */
class JsonLog {

    private final JsonMapper json;

    JsonLog(JsonMapper json) {
        this.json = json;
    }

    void info(String message, String correlationId) {
        write("INFO", message, correlationId, null);
    }

    /** Leaves out the messages of the exceptions, because they may contain someone's e-mail. */
    void error(String message, String correlationId, Throwable error) {
        var types = Stream.iterate(error, e -> e != null, Throwable::getCause)
                .map(e -> e.getClass().getName()).collect(Collectors.joining(" < "));
        var origin = error.getStackTrace().length == 0 ? "" : " at " + error.getStackTrace()[0];
        write("ERROR", message, correlationId, types + origin);
    }

    private void write(String level, String message, String correlationId, String error) {
        var line = new LinkedHashMap<String, Object>();
        line.put("@timestamp", Instant.now().toString());
        line.put("log", Map.of("level", level));
        line.put("service", Map.of("name", "notifications"));
        line.put("message", message);
        if (correlationId != null) {
            line.put("correlationId", correlationId);
        }
        if (error != null) {
            line.put("error", Map.of("type", error));
        }
        System.out.println(json.writeValueAsString(line));
    }
}
