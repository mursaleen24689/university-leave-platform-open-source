package com.example.leaveplatform.admin;

/**
 * A kind of leave as the office maintains it - including the closed ones, which
 * is the difference between this and what an applicant is offered.
 *
 * <p>{@code requests} and {@code balanceRows} say how much of the record already
 * stands on this type. Closing it does not remove any of that, so the person
 * about to close it should see the figures first.
 */
public record LeaveTypeSummary(
        Long id,
        String code,
        String name,
        int annualAllowance,
        Integer maxContinuousDays,
        boolean documentRequired,
        boolean allowsCompensatory,
        boolean active,
        long requests,
        long balanceRows) {
}
