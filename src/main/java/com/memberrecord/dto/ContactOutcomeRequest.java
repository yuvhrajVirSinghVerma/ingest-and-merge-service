package com.memberrecord.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record ContactOutcomeRequest(
        @NotBlank @JsonProperty("member_key") String memberKey,
        @NotBlank @JsonProperty("outcome") String outcome,
        @NotBlank @JsonProperty("occurred_at") String occurredAt) {
}
