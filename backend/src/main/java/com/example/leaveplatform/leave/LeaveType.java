package com.example.leaveplatform.leave;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "leave_type")
public class LeaveType {

    public static final String CASUAL = "CL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(name = "annual_allowance", nullable = false)
    private int annualAllowance;

    /**
     * The longest one request of this type may be, in counted leave days. Null
     * means the type sets no limit: a year's quota is {@link #annualAllowance},
     * and only a rule about a single spell of leave belongs here. Casual leave
     * has none, which is what the earlier application did.
     */
    @Column(name = "max_continuous_days")
    private Integer maxContinuousDays;

    /**
     * Whether a request has to quote a supporting document. What is quoted is a
     * reference, not a file - the platform stores no documents - because the
     * number an approver reads before signing is the part that has to survive in
     * the record.
     */
    @Column(name = "document_required", nullable = false)
    private boolean documentRequired;

    /**
     * Whether "approve as compensatory" is offered for this type. That approval
     * grants the days without spending any, which is the right answer to duty on
     * a holiday and the wrong answer to leave a person is owed anyway.
     */
    @Column(name = "allows_compensatory", nullable = false)
    private boolean allowsCompensatory;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    protected LeaveType() {
    }

    /**
     * A kind of leave as the office opens one. It opens active, because a type
     * that is added and left closed is a row nobody can see the effect of, and
     * the code cannot be chosen twice over or changed afterwards: it is what an
     * approver reads on a signed sheet and what a balance row is keyed by.
     */
    public LeaveType(String code, String name, int annualAllowance, Integer maxContinuousDays,
            boolean documentRequired, boolean allowsCompensatory) {
        this.code = code;
        this.name = name;
        this.annualAllowance = annualAllowance;
        this.maxContinuousDays = maxContinuousDays;
        this.documentRequired = documentRequired;
        this.allowsCompensatory = allowsCompensatory;
        this.active = true;
    }

    public void rename(String name) {
        this.name = name;
    }

    /**
     * The year's quota for a person who has not spent any of it. It reaches the
     * balance rows that are created after the change, and not the ones already
     * written - a corrected year is the balance screen's job, row by row.
     */
    public void changeAllowanceTo(int annualAllowance) {
        this.annualAllowance = annualAllowance;
    }

    public void changeRules(Integer maxContinuousDays, boolean documentRequired, boolean allowsCompensatory) {
        this.maxContinuousDays = maxContinuousDays;
        this.documentRequired = documentRequired;
        this.allowsCompensatory = allowsCompensatory;
    }

    public void activate() {
        this.active = true;
    }

    /**
     * Stops new requests only. The requests and balances already written keep
     * their row, so a closed type still shows on a register and in a person's
     * history - which is why there is no delete.
     */
    public void deactivate() {
        this.active = false;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public int getAnnualAllowance() {
        return annualAllowance;
    }

    public Integer getMaxContinuousDays() {
        return maxContinuousDays;
    }

    public boolean isDocumentRequired() {
        return documentRequired;
    }

    public boolean allowsCompensatory() {
        return allowsCompensatory;
    }

    public boolean isActive() {
        return active;
    }
}
