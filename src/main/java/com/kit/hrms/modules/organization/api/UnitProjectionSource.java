package com.kit.hrms.modules.organization.api;

import java.util.List;

public interface UnitProjectionSource {

    /** Fails on a cycle or a missing parent. */
    List<PublishedUnit> capture();
}
