package com.example.leaveplatform.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.core.userdetails.UserDetails;
import com.example.leaveplatform.leave.LeaveApplication;
import com.example.leaveplatform.leave.LeaveApplicationResponse;
import com.example.leaveplatform.leave.LeaveBalanceResponse;
import com.example.leaveplatform.leave.LeaveFilter;
import com.example.leaveplatform.leave.LeaveRuleException;
import com.example.leaveplatform.leave.LeaveService;
import com.example.leaveplatform.leave.SubmitLeaveRequest;
import com.example.leaveplatform.notification.NotificationService;

/**
 * The employee's own leave: the balance of every kind they may ask for, a
 * request form and the history of their requests. All rules are enforced by
 * {@link LeaveService}; this screen only shows what the service returns.
 */
@Route("leave")
@PageTitle("My leave - University Leave Platform")
@PermitAll
public class MyLeaveView extends VerticalLayout {

    /** Said once, because it is true of every type and of the year's balance. */
    private static final String YEAR_HELP = "Each year has its own balance, so one request cannot"
            + " cross into the next year.";

    private final LeaveService leave;
    private final AuthenticationContext authentication;

    private final VerticalLayout balanceLines = new VerticalLayout();
    private final FilterRow filters = new FilterRow(true, "Filter", this::refresh);
    private final Paragraph shown = new Paragraph();
    private final Select<LeaveBalanceResponse> type = new Select<>();
    private final DatePicker start = new DatePicker("First day of leave");
    private final DatePicker end = new DatePicker("Last day of leave");
    private final TextField document = new TextField("Supporting document");
    private final TextArea reason = new TextArea("Reason");
    private final Grid<LeaveApplicationResponse> grid = new Grid<>(LeaveApplicationResponse.class, false);

    /**
     * The code picked before the list was read again, so a refresh that follows
     * a submission keeps the applicant on the kind of leave they meant rather
     * than jumping them back to the first in the list.
     */
    private String pickedCode;

    public MyLeaveView(LeaveService leave, AuthenticationContext authentication,
            NotificationService notifications) {
        this.leave = leave;
        this.authentication = authentication;

        balanceLines.setPadding(false);
        balanceLines.setSpacing(false);

        type.setLabel("Kind of leave");
        type.setItemLabelGenerator(LeaveBalanceResponse::leaveTypeName);
        type.setRequiredIndicatorVisible(true);
        type.addValueChangeListener(event -> pickedCode = event.getValue() == null
                ? null : event.getValue().leaveTypeCode());

        start.setRequiredIndicatorVisible(true);
        end.setHelperText("Leave blank for a single day. " + YEAR_HELP);
        // The same rule the service enforces, at the picker: a last day before the
        // first day is not a request anybody can send, so it is not offered.
        start.addValueChangeListener(event -> {
            LocalDate from = event.getValue();
            end.setMin(from);
            if (leftBehind(from, end.getValue())) {
                end.clear();
            }
        });
        document.setMaxLength(LeaveApplication.MAX_DOCUMENT_REFERENCE);
        document.setWidthFull();
        reason.setWidthFull();
        shown.addClassName("app-empty");

        Button submit = new Button("Submit request", event -> submit());
        HorizontalLayout dates = Rows.wrap(start, end);

        grid.addColumn(LeaveApplicationResponse::reference).setHeader("Reference").setAutoWidth(true);
        grid.addColumn(LeaveApplicationResponse::leaveTypeName).setHeader("Type").setAutoWidth(true);
        grid.addColumn(LeaveApplicationResponse::startDate).setHeader("From").setAutoWidth(true);
        grid.addColumn(LeaveApplicationResponse::endDate).setHeader("To").setAutoWidth(true);
        grid.addColumn(LeaveApplicationResponse::days).setHeader("Days").setAutoWidth(true);
        grid.addColumn(MyLeaveView::statusText).setHeader("Status").setAutoWidth(true);
        grid.addColumn(LeaveApplicationResponse::remarks).setHeader("Remarks").setAutoWidth(true);
        grid.addColumn(LeaveApplicationResponse::reason).setHeader("Reason").setAutoWidth(true);
        grid.addColumn(LeaveApplicationResponse::documentReference).setHeader("Document")
                .setAutoWidth(true);
        grid.addComponentColumn(this::actionButton).setHeader("Action").setAutoWidth(true);
        Grids.scrollable(grid);
        Grids.emptyText(grid, "No request this year yet. Use the form above to send the first one.");

        VerticalLayout content = new VerticalLayout(
                new H2("My leave"), balanceLines, new H3("Request leave"), type, dates, document,
                reason, submit,
                new H3("My requests"), filters, shown, grid, new CreditFooter());
        content.addClassName("app-page");
        content.setPadding(false);

        add(new BrandHeader(authentication, notifications), content);
        setPadding(false);
        setSpacing(false);
        refresh();
    }

    private void submit() {
        LeaveBalanceResponse chosen = type.getValue();
        if (chosen == null) {
            Feedback.error("Choose the kind of leave you are asking for.");
            return;
        }
        LocalDate from = start.getValue();
        if (from == null) {
            Feedback.error("Choose the first day of leave.");
            return;
        }
        Feedback.run(() -> {
            LeaveApplicationResponse saved = leave.submit(username(), new SubmitLeaveRequest(
                    chosen.leaveTypeCode(), from, end.getValue(), reason.getValue(),
                    document.getValue()));
            start.clear();
            end.clear();
            document.clear();
            reason.clear();
            refresh();
            Feedback.success("Request sent: %d day(s) of %s from %s, %s.".formatted(
                    saved.days(), saved.leaveTypeName(), saved.startDate(), saved.statusLabel()));
        });
    }

    private void refresh() {
        try {
            List<LeaveBalanceResponse> standing = leave.balances(username());
            showBalance(standing);
            pickType(standing);
            LeaveFilter filter = filters.value();
            var found = leave.myApplications(username(), filter);
            grid.setItems(found);
            shown.setText(ListNote.ofLeave(found.size(), filter));
            shown.setVisible(!found.isEmpty());
            Grids.emptyText(grid, filter.isAny()
                    ? "No request this year yet. Use the form above to send the first one."
                    : "Nothing matches %s. Widen the dates or choose another status."
                            .formatted(filter.describe()));
        } catch (LeaveRuleException exception) {
            Feedback.error(exception);
        } catch (RuntimeException exception) {
            Feedback.error("Could not load your leave. Please sign in again.");
        }
    }

    /**
     * One line per kind of leave the person may ask for, whether or not a balance
     * row exists for it yet: a type with nothing spent is a choice they have, and
     * hiding it would tell them the opposite.
     */
    private void showBalance(List<LeaveBalanceResponse> standing) {
        balanceLines.removeAll();
        for (LeaveBalanceResponse balance : standing) {
            Paragraph line = new Paragraph("%s: %d of %d day(s) left, %d used.".formatted(
                    balance.leaveTypeName(), balance.remaining(), balance.allocated(),
                    balance.used()));
            balanceLines.add(line);
            if (balance.documentRequired()) {
                Paragraph note = new Paragraph("A request of %s has to quote the supporting document."
                        .formatted(balance.leaveTypeName()));
                note.addClassName("app-muted");
                balanceLines.add(note);
            }
        }
    }

    /**
     * Fills the picker with what the service says is open and puts back the kind
     * of leave the person was on. The rules of that type are then said at the
     * form, so a limit is met before it is broken rather than after.
     */
    private void pickType(List<LeaveBalanceResponse> standing) {
        // Read before the items are replaced: putting new rows in clears the
        // selection, and the listener that follows would forget what was picked.
        String wanted = pickedCode;
        type.setItems(standing);
        LeaveBalanceResponse chosen = standing.stream()
                .filter(balance -> balance.leaveTypeCode().equals(wanted))
                .findFirst()
                .orElse(standing.isEmpty() ? null : standing.get(0));
        pickedCode = chosen == null ? null : chosen.leaveTypeCode();
        type.setValue(chosen);
        describeRules(chosen);
    }

    /** The chosen type's own limits, asked of the form before the service refuses it. */
    private void describeRules(LeaveBalanceResponse chosen) {
        if (chosen == null) {
            return;
        }
        Integer longest = chosen.maxContinuousDays();
        end.setHelperText(longest == null
                ? "Leave blank for a single day. " + YEAR_HELP
                : "Leave blank for a single day. One request of %s covers at most %d day(s), and %s"
                        .formatted(chosen.leaveTypeName(), longest, YEAR_HELP));
        document.setRequiredIndicatorVisible(chosen.documentRequired());
        document.setHelperText(chosen.documentRequired()
                ? "%s needs it: the certificate or sanction order number and its date, as on the paper."
                        .formatted(chosen.leaveTypeName())
                : "Optional here: the number of a certificate or sanction order, if you have one.");
    }

    /** The row offers a withdraw only while the request is still waiting. */
    private Component actionButton(LeaveApplicationResponse application) {
        if (!application.status().isOpen()) {
            Span done = new Span("-");
            done.addClassName("app-muted");
            return done;
        }
        Button withdraw = new Button("Withdraw", event -> askWithdraw(application));
        withdraw.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_SMALL);
        return withdraw;
    }

    private void askWithdraw(LeaveApplicationResponse application) {
        RemarkDialog.open(
                "Withdraw the %d day(s) from %s to %s?".formatted(
                        application.days(), application.startDate(), application.endDate()),
                "Nobody has decided it yet, so nothing is deducted from your balance. The request "
                        + "stays in your history as withdrawn.",
                "Withdraw", "Request withdrawn.",
                remarks -> leave.withdraw(username(), application.id(), remarks));
    }

    /**
     * Whether the last day of a request is now left behind by the first day.
     * Empty on either side is not left behind - a one-day request carries no
     * last day at all.
     */
    static boolean leftBehind(LocalDate from, LocalDate untilNow) {
        return from != null && untilNow != null && untilNow.isBefore(from);
    }

    private static String statusText(LeaveApplicationResponse application) {
        if (application.compensated()) {
            return application.statusLabel() + " (compensatory leave)";
        }
        return application.statusLabel();
    }

    private String username() {
        return authentication.getAuthenticatedUser(UserDetails.class)
                .map(UserDetails::getUsername)
                .orElseThrow();
    }
}
