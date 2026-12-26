package com.memberrecord.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record MemberLookupRequest(@NotBlank @JsonProperty("member_key") String memberKey) {
}
