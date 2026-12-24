package com.kit.hrms.modules.organization.api;

import com.kit.hrms.common.workflow.RouteReason;
import com.kit.hrms.common.workflow.RouteTarget;
import java.util.UUID;

public record DecisionRoute(RouteTarget target, UUID supervisorEmployeeId, RouteReason reason) {
}
