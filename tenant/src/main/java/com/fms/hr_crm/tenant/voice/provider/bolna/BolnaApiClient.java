package com.fms.hr_crm.tenant.voice.provider.bolna;

import com.fasterxml.jackson.databind.JsonNode;
import feign.Request;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.net.URI;

/**
 * Bolna REST API, limited to the documented endpoints we use (https://www.bolna.ai/docs/api-reference).
 * The {@link URI} argument sets the base URL per tenant configuration and {@link Request.Options} sets that
 * configuration's timeouts. Responses are read as JSON trees because Bolna's field types vary (e.g. durations
 * appear as numbers and as strings). Feign logging is off by default, so bodies and keys are never logged.
 */
@FeignClient(name = "bolna-api", url = "${voice.bolna.base-url:https://api.bolna.ai}")
public interface BolnaApiClient {

    /** POST /call: queue an outbound call. Returns {"message":"done","status":"queued","execution_id":"..."}. */
    @PostMapping(value = "/call", consumes = "application/json")
    JsonNode makeCall(URI baseUrl, Request.Options options,
                      @RequestHeader("Authorization") String authorization,
                      @RequestBody BolnaMakeCallRequest request);

    /** GET /executions/{execution_id}: the call's current state, transcript, recording and cost. */
    @GetMapping("/executions/{executionId}")
    JsonNode getExecution(URI baseUrl, Request.Options options,
                          @RequestHeader("Authorization") String authorization,
                          @PathVariable("executionId") String executionId);

    /** POST /call/{execution_id}/stop: stops a queued or scheduled call (not one already in progress). */
    @PostMapping("/call/{executionId}/stop")
    JsonNode stopCall(URI baseUrl, Request.Options options,
                      @RequestHeader("Authorization") String authorization,
                      @PathVariable("executionId") String executionId);
}
