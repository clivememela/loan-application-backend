package za.co.titandynamix.backend.enums;

public enum ApplicationStatus {
    SUBMITTED,
    UNDER_REVIEW,
    DOCS_REQUIRED,
    APPROVED,
    REJECTED;

    public String responsibleRole() {
        return switch (this) {
            case DOCS_REQUIRED -> "CUSTOMER";
            case SUBMITTED, UNDER_REVIEW -> "BANKER";
            case APPROVED, REJECTED -> "COMPLETED";
        };
    }
}