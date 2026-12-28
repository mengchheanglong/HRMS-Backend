package com.kit.hrms.modules.report.service;

import com.kit.hrms.common.response.Ref;
import com.kit.hrms.modules.report.dto.HeadcountReportResponse.HeadcountRow;
import com.kit.hrms.modules.report.dto.HeadcountReportResponse.HeadcountTotals;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Applies Rule 4 (small-group suppression, POL-HRMS-21) to leadership reports:
 * - No group under {@code minGroup} (default 3) people is shown.
 * - Smaller groups combine into "Other units"; if that is still under {@code minGroup},
 *   the next smallest unit joins it.
 * - If one row (or fewer) remains, only the total is shown.
 * - A total under {@code minGroup} is reported as "fewer than <minGroup>" with suppressed = true.
 */
public final class SmallGroupSuppressor {

    public static final String OTHER_UNITS_LABEL = "Other units";

    private SmallGroupSuppressor() {
    }

    public record UnitCount(Ref department, String label, long count) {
    }

    public record SuppressedHeadcount(List<HeadcountRow> rows, HeadcountTotals totals) {
    }

    public static SuppressedHeadcount suppressHeadcount(List<UnitCount> rawActiveUnits,
            long totalActive, long totalInactive, long totalSeparated, long totalAll, int minGroup) {
        int threshold = Math.max(1, minGroup);

        List<UnitCount> positive = rawActiveUnits.stream()
                .filter(u -> u.count() > 0)
                .toList();

        List<UnitCount> kept = new ArrayList<>();
        long otherActive = 0L;
        for (UnitCount unit : positive) {
            if (unit.count() >= threshold) {
                kept.add(unit);
            } else {
                otherActive += unit.count();
            }
        }

        // Sort kept ascending by count (then label) so we pull the next smallest unit if "Other units" < threshold.
        kept.sort(Comparator.comparingLong(UnitCount::count).thenComparing(UnitCount::label));
        while (otherActive > 0 && otherActive < threshold && !kept.isEmpty()) {
            UnitCount smallest = kept.removeFirst();
            otherActive += smallest.count();
        }

        List<HeadcountRow> candidateRows = new ArrayList<>();
        kept.sort(Comparator.comparing(UnitCount::label));
        for (UnitCount unit : kept) {
            candidateRows.add(new HeadcountRow(unit.department(), unit.label(), unit.count(), null, null, null));
        }
        if (otherActive >= threshold) {
            candidateRows.add(new HeadcountRow(null, OTHER_UNITS_LABEL, otherActive, null, null, null));
        }

        // If one row remains (or total < threshold), only the total is shown.
        List<HeadcountRow> visibleRows = candidateRows.size() <= 1 ? List.of() : List.copyOf(candidateRows);

        boolean suppressed = totalActive > 0 && totalActive < threshold;
        Long reportedActive = suppressed ? null : totalActive;
        String activeLabel = suppressed ? "fewer than " + threshold : Long.toString(totalActive);

        // Leadership viewer gets active per unit and one status total for the institution.
        Long reportedInactive = (totalInactive > 0 && totalInactive < threshold) ? null : totalInactive;
        Long reportedSeparated = (totalSeparated > 0 && totalSeparated < threshold) ? null : totalSeparated;
        Long reportedTotal = (totalAll > 0 && totalAll < threshold) ? null : totalAll;

        HeadcountTotals totals = new HeadcountTotals(
                reportedActive, activeLabel, reportedInactive, reportedSeparated, reportedTotal, suppressed);
        return new SuppressedHeadcount(visibleRows, totals);
    }
}
