package com.hmdm.persistence.domain;

import java.util.concurrent.TimeUnit;

/** Server-owned, confirmed active SIM sets. Null is unknown; the empty string is a known empty set.
 * Sets are sorted, comma-separated validated ICCIDs (digits only). Never log them.
 */
public class SimInventoryHistory {
    private static final long MIN_CONFIRM_MS = TimeUnit.SECONDS.toMillis(30);
    private static final long MAX_CONFIRM_MS = TimeUnit.HOURS.toMillis(24);
    public static final String BASELINE = "simInventoryBaseline";
    public static final String ADDED = "simAdded";
    public static final String REMOVED = "simRemoved";
    public static final String CHANGED = "simChanged";

    private String baseline;
    private String candidate;
    private Long candidateAt;
    private Long observedAt;

    public String getBaseline() { return baseline; }
    public void setBaseline(String v) { baseline = v; }
    public String getCandidate() { return candidate; }
    public void setCandidate(String v) { candidate = v; }
    public Long getCandidateAt() { return candidateAt; }
    public void setCandidateAt(Long v) { candidateAt = v; }
    public Long getObservedAt() { return observedAt; }
    public void setObservedAt(Long v) { observedAt = v; }

    public static boolean isServerEvent(String type) {
        return BASELINE.equals(type) || ADDED.equals(type) || REMOVED.equals(type) || CHANGED.equals(type);
    }

    /** Apply a fresh observation. Unknown evidence cancels the candidate, never the baseline.
     * Return a timeline event type only on the initial baseline or a confirmed change.
     */
    public String observe(String current, long now) {
        if (observedAt != null && now <= observedAt) return null;
        observedAt = now;
        if (current == null || current.equals(baseline)) {
            clearCandidate();
            return null;
        }
        if (baseline == null) {
            baseline = current;
            clearCandidate();
            return BASELINE;
        }
        if (!current.equals(candidate) || candidateAt == null || now - candidateAt > MAX_CONFIRM_MS) {
            candidate = current;
            candidateAt = now;
            return null;
        }
        if (now - candidateAt < MIN_CONFIRM_MS) return null;
        String old = baseline;
        baseline = current;
        clearCandidate();
        java.util.Set<String> before = identifiers(old);
        java.util.Set<String> after = identifiers(current);
        if (after.containsAll(before)) return ADDED;
        if (before.containsAll(after)) return REMOVED;
        return CHANGED;
    }

    private void clearCandidate() {
        candidate = null;
        candidateAt = null;
    }

    private static java.util.Set<String> identifiers(String value) {
        return value.isEmpty() ? java.util.Collections.emptySet()
                : new java.util.HashSet<>(java.util.Arrays.asList(value.split(",")));
    }

    /** Human-readable association history, scoped to the existing device events API. */
    public static String detail(String previous, String current) {
        return previous == null ? "ICCID: " + display(current)
                : "ICCID: " + display(previous) + " → " + display(current);
    }

    private static String display(String value) {
        return value.isEmpty() ? "—" : value.replace(",", ", ");
    }
}
