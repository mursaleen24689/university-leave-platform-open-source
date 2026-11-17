package com.example.leaveplatform.leave;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * The browser sends dates only; the server computes the day count from the
 * holiday calendar so a tampered request cannot claim fewer days.
 *
 * <p>The leave type is named, not assumed. It used to be absent, and the service
 * filled in casual leave - which was fine while casual leave was the only type and
 * would be a silent guess the moment there were two. An approver signs paper that
 * says which kind of leave was granted, so the request has to say it too.
 */
public record SubmitLeaveRequest(
        @NotBlank(message = "Choose the kind of leave you are asking for.") String leaveTypeCode,
        @NotNull LocalDate startDate,
        LocalDate endDate,
        @Size(max = 1000) String reason,
        /**
         * The certificate or sanction order quoted. {@link LeaveService} refuses
         * the request without it when the type asks for one ({@link
         * LeaveType#isDocumentRequired()}) and keeps it when it is volunteered for
         * a type that does not ask, because a number the applicant wrote down is
         * part of what they applied on.
         */
        @Size(max = LeaveApplication.MAX_DOCUMENT_REFERENCE) String documentReference) {
}
