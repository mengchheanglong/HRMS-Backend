package com.kit.hrms.modules.leave.api;

import java.util.List;

/** For reports. */
public interface LeaveFigures {

    List<LeaveFigure> forYear(LeaveFigureFilter filter);
}
