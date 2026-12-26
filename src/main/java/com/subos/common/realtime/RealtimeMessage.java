package com.subos.common.realtime;

import com.fasterxml.jackson.databind.JsonNode;

public record RealtimeMessage(String destination, JsonNode payload) {
}
