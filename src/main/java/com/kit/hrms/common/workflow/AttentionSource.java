package com.kit.hrms.common.workflow;

import java.util.List;

/** Matters that HR should look at. Several modules implement it; Spring injects all of them as a list. */
public interface AttentionSource {

    List<AttentionItemRef> items(AttentionQuery query);
}
