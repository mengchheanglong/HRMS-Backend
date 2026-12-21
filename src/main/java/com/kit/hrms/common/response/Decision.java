package com.kit.hrms.common.response;

import java.time.Instant;

public record Decision(Ref decidedBy, Instant decidedAt, String reason) {
}
