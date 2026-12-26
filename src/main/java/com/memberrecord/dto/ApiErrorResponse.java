package com.memberrecord.dto;

import com.memberrecord.logging.LogFieldNames;
import org.slf4j.MDC;

/** The one error shape every endpoint returns. */
public record ApiErrorResponse(Detail error) {

    public record Detail(String code, String message, String requestId) {
    }

    public static ApiErrorResponse of(String code, String message) {
        return new ApiErrorResponse(new Detail(code, message, MDC.get(LogFieldNames.REQUEST_ID)));
    }
}
