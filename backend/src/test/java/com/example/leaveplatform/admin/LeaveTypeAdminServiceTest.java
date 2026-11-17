package com.example.leaveplatform.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import com.example.leaveplatform.audit.AuditAction;
import com.example.leaveplatform.audit.AuditService;
import com.example.leaveplatform.leave.LeaveApplicationRepository;
import com.example.leaveplatform.leave.LeaveBalanceRepository;
import com.example.leaveplatform.leave.LeaveType;
import com.example.leaveplatform.leave.LeaveTypeRepository;

/**
 * The office's own hand on the kinds of leave. What matters here is that a rule is
 * never quietly rewritten behind a request that was already filed, and that nobody
 * can lose the history of a kind of leave by closing it - so the tests check the
 * sentence written into the audit trail as closely as they check the columns.
 */
class LeaveTypeAdminServiceTest {

    private final LeaveTypeRepository types = mock(LeaveTypeRepository.class);
    private final LeaveApplicationRepository applications = mock(LeaveApplicationRepository.class);
    private final LeaveBalanceRepository balances = mock(LeaveBalanceRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final LeaveTypeAdminService service =
            new LeaveTypeAdminService(types, applications, balances, audit);

    @BeforeEach
    void saveReturnsTheRow() {
        when(types.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void aNewKindOfLeaveIsOpenedActiveWithItsOwnRules() {
        service.create("ml", "  Medical Leave  ", 30, null, true, false);

        ArgumentCaptor<LeaveType> saved = ArgumentCaptor.forClass(LeaveType.class);
        verify(types).save(saved.capture());
        LeaveType created = saved.getValue();
        // The code reaches a form and a balance row, so it is stored the way it is read.
        assertThat(created.getCode()).isEqualTo("ML");
        assertThat(created.getName()).isEqualTo("Medical Leave");
        assertThat(created.getAnnualAllowance()).isEqualTo(30);
        assertThat(created.getMaxContinuousDays()).isNull();
        assertThat(created.isDocumentRequired()).isTrue();
        assertThat(created.allowsCompensatory()).isFalse();
        assertThat(created.isActive()).isTrue();
        verify(audit).record(eq(AuditAction.LEAVE_TYPE_CREATED), eq("LEAVE_TYPE"), any(),
                eq("Opened ML (Medical Leave): 30 day(s) a year; a request is not capped;"
                        + " a document must be quoted; compensatory approval is not offered."));
    }

    @Test
    void aCodeIsTakenOnceIncludingTheKindsOfLeaveThatAreClosed() {
        when(types.existsByCode("CL")).thenReturn(true);

        assertThatThrownBy(() -> service.create("cl", "Copycat Leave", 25, null, false, true))
                .isInstanceOf(AdminException.class)
                .hasMessageContaining("already exists")
                .hasMessageContaining("different code");
        verify(types, never()).save(any());
    }

    @Test
    void aCodeThatWouldNotReadOnPaperIsRefusedBeforeAnythingIsSaved() {
        assertThatThrownBy(() -> service.create(" ", "No Code", 10, null, false, true))
                .isInstanceOf(AdminException.class)
                .hasMessageContaining("short code");
        assertThatThrownBy(() -> service.create("M", "One Letter", 10, null, false, true))
                .isInstanceOf(AdminException.class)
                .hasMessageContaining("2-20 letters, digits or hyphens");
        assertThatThrownBy(() -> service.create("MEDICAL LEAVE", "Spaces", 10, null, false, true))
                .isInstanceOf(AdminException.class)
                .hasMessageContaining("2-20 letters, digits or hyphens");
        verify(types, never()).save(any());
    }

    @Test
    void theDaysForAYearAreANumberInTheOfficeMeasured() {
        assertThatThrownBy(() -> service.create("ML", "Medical Leave", null, null, false, true))
                .isInstanceOf(AdminException.class)
                .hasMessageContaining("days this kind of leave grants for a year");
        assertThatThrownBy(() -> service.create("ML", "Medical Leave", 400, null, false, true))
                .isInstanceOf(AdminException.class)
                .hasMessageContaining("between 0 and 365");
    }

    @Test
    void aLimitOfZeroIsNotTheSameThingAsNoLimitAtAll() {
        // A cap of zero would refuse every request of the kind, which is what
        // closing it is for; an empty box means no cap. Only those two readings
        // are allowed through.
        assertThatThrownBy(() -> service.create("ML", "Medical Leave", 30, 0, false, true))
                .isInstanceOf(AdminException.class)
                .hasMessageContaining("or left empty for no limit");
    }

    @Test
    void anEditSaysWhichFiguresItMoved() {
        when(types.findById(1L)).thenReturn(Optional.of(existing("ML", "Medical Leave", 30, null, true, true, true)));

        service.update(1L, "Medical Leave", 20, 10, false, true);

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(audit).record(eq(AuditAction.LEAVE_TYPE_UPDATED), eq("LEAVE_TYPE"), any(), detail.capture());
        assertThat(detail.getValue())
                .contains("allowance from 30 to 20 day(s) a year")
                .contains("longest one request from no limit to 10 day(s)")
                .contains("a supporting document is no longer asked for")
                .doesNotContain("name from")
                .doesNotContain("compensatory approval")
                .endsWith("Requests already made keep their days and balance rows keep their figures.");
        verify(types).findById(1L);
    }

    @Test
    void anEditThatMovesNothingIsRefusedRatherThanAudited() {
        when(types.findById(1L)).thenReturn(Optional.of(existing("ML", "Medical Leave", 30, null, true, true, true)));

        assertThatThrownBy(() -> service.update(1L, "Medical Leave", 30, null, true, true))
                .isInstanceOf(AdminException.class)
                .hasMessageContaining("Nothing changed");
        verify(audit, never()).record(any(), any(), any(), any());
    }

    @Test
    void aKindOfLeaveThatIsNotThereIsNotFoundNotRefused() {
        when(types.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, "Gone", 10, null, false, true))
                .isInstanceOf(ResponseStatusException.class);
        verify(audit, never()).record(any(), any(), any(), any());
    }

    @Test
    void closingAKindOfLeaveKeepsEveryRequestAlreadyMade() {
        LeaveType type = existing("ML", "Medical Leave", 30, null, true, true, true);
        when(types.findById(1L)).thenReturn(Optional.of(type));
        when(applications.countByLeaveTypeId(any())).thenReturn(7L);

        service.setActive(1L, false);

        assertThat(type.isActive()).isFalse();
        verify(types, never()).delete(any());
        verify(audit).record(eq(AuditAction.LEAVE_TYPE_DEACTIVATED), eq("LEAVE_TYPE"), any(),
                eq("Closed ML (Medical Leave). It keeps its 7 request(s) on the register;"
                        + " nobody can ask for a new one of this kind."));
    }

    @Test
    void aTypeIsNotOpenedTwiceOver() {
        when(types.findById(1L)).thenReturn(Optional.of(existing("ML", "Medical Leave", 30, null, true, true, true)));

        assertThatThrownBy(() -> service.setActive(1L, true))
                .isInstanceOf(AdminException.class)
                .hasMessageContaining("is already open");
    }

    @Test
    void theListCarriesTheFiguresThatTellWhetherACloseIsSafe() {
        when(types.findAllByOrderByCodeAsc()).thenReturn(List.of(existing("CL", "Casual Leave", 25, null, false, true, true)));
        when(applications.countByLeaveTypeId(any())).thenReturn(140L);
        when(balances.countByLeaveTypeId(any())).thenReturn(60L);

        LeaveTypeSummary row = service.list().get(0);

        assertThat(row.code()).isEqualTo("CL");
        assertThat(row.requests()).isEqualTo(140L);
        assertThat(row.balanceRows()).isEqualTo(60L);
        assertThat(LeaveTypeAdminService.rulesOf(row)).isEqualTo("25 day(s) a year; a request is not capped;"
                + " a document need not be quoted; compensatory approval is offered");
    }

    /** A row as the database holds it, built through the same constructor the screen uses. */
    private static LeaveType existing(String code, String name, int allowance, Integer longest,
            boolean documentRequired, boolean compensatory, boolean active) {
        LeaveType type = new LeaveType(code, name, allowance, longest, documentRequired, compensatory);
        if (!active) {
            type.deactivate();
        }
        return type;
    }
}
