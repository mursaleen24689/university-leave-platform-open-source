package com.example.leaveplatform.leave;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One leave request as the screens and the API read it, with the two rules of its
 * leave type that change what a person may do with the row.
 */
public record LeaveApplicationResponse(
        Long id,
        /** The number the printed application form quotes, for example LV-000123. */
        String reference,
        String employeeNo,
        String employeeName,
        String departmentName,
        String leaveTypeCode,
        String leaveTypeName,
        /** Whether this type may be granted without spending days; the queue offers the button only when it may. */
        boolean allowsCompensatory,
        LocalDate startDate,
        LocalDate endDate,
        int days,
        String reason,
        /** The certificate or sanction order quoted on the request, when any. */
        String documentReference,
        LeaveStatus status,
        String statusLabel,
        boolean compensated,
        String remarks,
        Instant submittedAt) {
}
