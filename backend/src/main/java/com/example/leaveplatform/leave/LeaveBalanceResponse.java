package com.example.leaveplatform.leave;

/**
 * One employee's standing for one kind of leave in one year. The two last
 * fields come from the type and not from the balance row, because they are the
 * rules an applicant is asked to plan around before filing, not figures the
 * office ever corrects.
 */
public record LeaveBalanceResponse(
        String leaveTypeCode,
        String leaveTypeName,
        int year,
        int allocated,
        int used,
        int remaining,
        Integer maxContinuousDays,
        boolean documentRequired) {
}
