package com.invoicedesk.domain;

public final class Enums {
    private Enums() {}

    public enum VendorStatus { APPROVED, BLOCKED }
    public enum PoStatus { OPEN, CLOSED }
    public enum RunStatus { QUEUED, RUNNING, APPROVED, NEEDS_REVIEW, REJECTED, FAILED }
    public enum StageStatus { PENDING, RUNNING, PASSED, FLAGGED, FAILED, SKIPPED }

    /** Ordered from best to worst: the decision is simply the worst outcome found. */
    public enum Outcome { PASS, NOTE, REVIEW, REJECT }

    public enum StageCode {
        INTAKE("Receive document"),
        EXTRACT("Read invoice"),
        VALIDATE("Check completeness"),
        VENDOR("Verify vendor"),
        PO_MATCH("Match purchase order"),
        DUPLICATE("Look for duplicates"),
        AMOUNT("Check amounts"),
        DECISION("Decide");

        private final String label;

        StageCode(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
