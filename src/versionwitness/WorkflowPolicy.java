package versionwitness;

import versionwitness.TrustRegistry.Role;

/** A deliberately small executable state machine for one document version. */
final class WorkflowPolicy {
    private String currentHash;
    private boolean supervisorApproved;
    private boolean companyApproved;
    private boolean finalized;

    boolean finalized() { return finalized; }
    String currentHash() { return currentHash; }

    void apply(Event event, Role role) {
        if (finalized) throw new IllegalArgumentException("no events are allowed after finalization");
        switch (event.kind) {
            case SUBMIT -> {
                require(role == Role.STUDENT, "SUBMIT requires STUDENT role");
                require(currentHash == null, "document already submitted");
                currentHash = event.documentHash;
            }
            case REVISE -> {
                require(role == Role.STUDENT, "REVISE requires STUDENT role");
                require(currentHash != null, "cannot revise before submission");
                require(!currentHash.equals(event.documentHash), "revision must change document bytes");
                currentHash = event.documentHash;
                supervisorApproved = false;
                companyApproved = false;
            }
            case SUPERVISOR_APPROVE -> {
                require(role == Role.SUPERVISOR, "supervisor approval requires SUPERVISOR role");
                requireCurrent(event);
                require(!supervisorApproved, "duplicate supervisor approval");
                supervisorApproved = true;
            }
            case COMPANY_APPROVE -> {
                require(role == Role.COMPANY, "company approval requires COMPANY role");
                requireCurrent(event);
                require(!companyApproved, "duplicate company approval");
                companyApproved = true;
            }
            case FINALIZE -> {
                require(role == Role.COORDINATOR, "FINALIZE requires COORDINATOR role");
                requireCurrent(event);
                require(supervisorApproved && companyApproved,
                        "current document version lacks both fresh approvals");
                finalized = true;
            }
        }
    }

    private void requireCurrent(Event event) {
        require(currentHash != null, "document has not been submitted");
        require(currentHash.equals(event.documentHash),
                "event refers to an old or different document version");
    }

    private static void require(boolean condition, String reason) {
        if (!condition) throw new IllegalArgumentException(reason);
    }
}
