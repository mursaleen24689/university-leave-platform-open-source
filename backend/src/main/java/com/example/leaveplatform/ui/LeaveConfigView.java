package com.example.leaveplatform.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.RolesAllowed;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import com.example.leaveplatform.admin.BalanceAdminService;
import com.example.leaveplatform.admin.BalanceSummary;
import com.example.leaveplatform.admin.EmployeeAdminService;
import com.example.leaveplatform.admin.EmployeeSummary;
import com.example.leaveplatform.admin.HolidayAdminService;
import com.example.leaveplatform.admin.HolidaySummary;
import com.example.leaveplatform.admin.LeaveTypeAdminService;
import com.example.leaveplatform.admin.LeaveTypeSummary;
import com.example.leaveplatform.notification.NotificationService;

/**
 * The three pieces of leave configuration that the earlier admin panel kept and
 * this platform had no screen for: the public holiday calendar the day counter
 * reads, a corrected allowance for one employee's year, and the kinds of leave
 * with the rules each one carries.
 *
 * <p>Deliberately not on the Administration screen. That screen already holds
 * faculties, departments, employees and accounts, and a fourth list there would
 * be harder to use than these three lists are here.
 */
@Route("leave-config")
@PageTitle("Leave configuration - University Leave Platform")
@RolesAllowed({"CENTRAL_ADMIN"})
public class LeaveConfigView extends VerticalLayout {

    private final HolidayAdminService holidays;
    private final BalanceAdminService balances;
    private final EmployeeAdminService employees;
    private final LeaveTypeAdminService leaveTypes;

    private final ComboBox<Integer> year = new ComboBox<>("Year");
    private final Grid<HolidaySummary> holidayGrid = new Grid<>(HolidaySummary.class, false);
    private final DatePicker holidayDate = new DatePicker("Date");
    private final TextField holidayName = new TextField("Holiday name");

    private final Grid<LeaveTypeSummary> typeGrid = new Grid<>(LeaveTypeSummary.class, false);

    private final TextField staffSearch = new TextField("Staff number, name or email");
    private final Grid<EmployeeSummary> staffGrid = new Grid<>(EmployeeSummary.class, false);
    private final Paragraph staffNote = new Paragraph(
            "Only the first " + EmployeeAdminService.SEARCH_LIMIT + " matches are listed. Type part of a"
                    + " name or the full staff number to narrow it down.");
    private final Grid<BalanceSummary> balanceGrid = new Grid<>(BalanceSummary.class, false);
    private final Paragraph balanceNote = new Paragraph("Find the person first.");
    private EmployeeSummary selected;

    public LeaveConfigView(HolidayAdminService holidays, BalanceAdminService balances,
            EmployeeAdminService employees, LeaveTypeAdminService leaveTypes,
            AuthenticationContext authentication, NotificationService notifications) {
        this.holidays = holidays;
        this.balances = balances;
        this.employees = employees;
        this.leaveTypes = leaveTypes;

        VerticalLayout content = new VerticalLayout(
                new H2("Leave configuration"),
                holidaySection(),
                typeSection(),
                balanceSection(),
                new CreditFooter());
        content.addClassName("app-page");
        content.setPadding(false);

        add(new BrandHeader(authentication, notifications), content);
        setPadding(false);
        setSpacing(false);
        refreshHolidays();
        refreshTypes();
    }

    private VerticalLayout holidaySection() {
        List<Integer> years = new ArrayList<>();
        int current = LocalDate.now().getYear();
        for (int value = current - 3; value <= current + 2; value++) {
            years.add(value);
        }
        year.setItems(years);
        year.setValue(current);
        year.addValueChangeListener(event -> refreshHolidays());

        holidayGrid.addColumn(HolidaySummary::date).setHeader("Date").setAutoWidth(true);
        holidayGrid.addColumn(HolidaySummary::name).setHeader("Holiday").setWidth("420px").setFlexGrow(1);
        holidayGrid.addComponentColumn(this::removeButton).setHeader("Action").setAutoWidth(true);
        Grids.emptyText(holidayGrid, "No holiday is listed for this year yet.");
        Grids.scrollable(holidayGrid, "16rem");

        Button add = new Button("Add to the calendar", event -> Feedback.run("Holiday added.", () -> {
            holidays.add(holidayDate.getValue(), holidayName.getValue());
            holidayDate.clear();
            holidayName.clear();
            refreshHolidays();
        }));
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        holidayName.setPlaceholder("for example Eid-ul-Fitr (2nd day)");
        HorizontalLayout addRow = Rows.wrap(holidayDate, holidayName, add);

        Paragraph note = new Paragraph("A day listed here is not counted as a leave day when a request"
                + " covers it. Changing the calendar does not re-count requests that were already made:"
                + " each request keeps the days the server counted when it was submitted.");
        note.addClassName("app-muted");

        return section("Public holiday calendar", year, note, addRow, holidayGrid);
    }

    /**
     * The kinds of leave, closed ones included - which is the difference between
     * this list and the choice an applicant is offered. The rules of a type are
     * printed as the one sentence the service enforces, so what the office reads
     * here is what a request is measured against.
     */
    private VerticalLayout typeSection() {
        typeGrid.addColumn(LeaveTypeSummary::code).setHeader("Code").setAutoWidth(true);
        typeGrid.addColumn(LeaveTypeSummary::name).setHeader("Kind of leave").setWidth("220px").setFlexGrow(1);
        typeGrid.addColumn(LeaveTypeAdminService::rulesOf).setHeader("Rules the platform applies")
                .setWidth("360px").setFlexGrow(2);
        typeGrid.addColumn(this::standingOf).setHeader("In use").setAutoWidth(true);
        typeGrid.addColumn(this::stateOf).setHeader("State").setAutoWidth(true);
        typeGrid.addComponentColumn(this::typeButtons).setHeader("Action").setAutoWidth(true);
        Grids.emptyText(typeGrid, "No kind of leave is set up, so nobody can file a request.");
        Grids.scrollable(typeGrid, "16rem");

        Button add = new Button("Add a kind of leave", event -> openTypeEditor(null));
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        Paragraph note = new Paragraph("The days a type grants and the rules beside it come from HR; a number"
                + " typed here is what a request will be measured against. Closing a type stops new requests"
                + " only - its requests stay on the register and its balance rows stay where they are, which is"
                + " why nothing here can be deleted. Changing an allowance does not rewrite a balance row that"
                + " is already written: correct a person's year in the list below it.");
        note.addClassName("app-muted");
        Paragraph gate = new Paragraph("Opening a second kind of leave changes nothing that is already"
                + " filed. The staff summary, the monthly sheet and the printed leave record name the"
                + " kind whose balance each figure is, and the day counts cover every kind, so a sheet"
                + " never adds up one allowance and calls it the year. See docs/LEAVE-RULES.md.");
        gate.addClassName("app-muted");

        return section("Kinds of leave", Rows.wrap(add), note, gate, typeGrid);
    }

    private VerticalLayout balanceSection() {
        staffSearch.setWidthFull();
        staffSearch.setMaxWidth("280px");
        staffSearch.setPlaceholder("at least two characters");
        staffNote.addClassName("app-muted");
        staffNote.setVisible(false);
        staffSearch.addKeyPressListener(Key.ENTER, event -> refreshStaff());
        Button find = new Button("Find", event -> refreshStaff());
        staffGrid.addColumn(EmployeeSummary::employeeNo).setHeader("Staff no").setAutoWidth(true);
        staffGrid.addColumn(EmployeeSummary::fullName).setHeader("Name").setAutoWidth(true);
        staffGrid.addColumn(EmployeeSummary::departmentName).setHeader("Department").setAutoWidth(true);
        staffGrid.addComponentColumn(this::balancesButton).setHeader("Action").setAutoWidth(true);
        Grids.emptyText(staffGrid, "Nobody matches that search. Try a staff number or part of a name.");
        Grids.scrollable(staffGrid, "16rem");

        balanceGrid.addColumn(BalanceSummary::leaveTypeName).setHeader("Leave type").setAutoWidth(true);
        balanceGrid.addColumn(BalanceSummary::year).setHeader("Year").setAutoWidth(true);
        balanceGrid.addColumn(BalanceSummary::allocated).setHeader("Granted").setAutoWidth(true);
        balanceGrid.addColumn(BalanceSummary::used).setHeader("Used").setAutoWidth(true);
        balanceGrid.addColumn(BalanceSummary::remaining).setHeader("Remaining").setAutoWidth(true);
        balanceGrid.addComponentColumn(this::adjustButton).setHeader("Action").setAutoWidth(true);
        Grids.emptyText(balanceGrid, "This person has no balance row yet. One appears with the first"
                + " approval, or from a correction made here.");
        Grids.scrollable(balanceGrid, "14rem");

        return section("Balance corrections", Rows.wrap(staffSearch, find), staffNote,
                staffGrid, balanceNote, balanceGrid);
    }

    private Button removeButton(HolidaySummary holiday) {
        Button remove = new Button("Remove", event -> RemarkDialog.confirm(
                "Remove " + holiday.date() + " (" + holiday.name() + ") from the calendar?",
                "Requests already counted keep their days; only future requests change.",
                "Remove", "Holiday removed.", () -> {
                    holidays.remove(holiday.id());
                    refreshHolidays();
                }));
        remove.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_SMALL);
        return remove;
    }

    private String standingOf(LeaveTypeSummary type) {
        return type.requests() + " request(s), " + type.balanceRows() + " balance row(s)";
    }

    private String stateOf(LeaveTypeSummary type) {
        return type.active() ? "Open" : "Closed";
    }

    private HorizontalLayout typeButtons(LeaveTypeSummary type) {
        Button edit = new Button("Edit", event -> openTypeEditor(type));
        edit.addThemeVariants(ButtonVariant.LUMO_SMALL);

        Button toggle = new Button(type.active() ? "Close" : "Open", event -> RemarkDialog.confirm(
                "%s %s (%s)?".formatted(type.active() ? "Close" : "Reopen", type.name(), type.code()),
                type.active()
                        ? "Nobody can ask for this kind of leave any more. Its %d request(s) stay on the register"
                                .formatted(type.requests())
                        + " and its %d balance row(s) stay as they are.".formatted(type.balanceRows())
                        : "It appears on the apply screen again, with the rules this list shows.",
                type.active() ? "Close" : "Open",
                type.active() ? "Kind of leave closed." : "Kind of leave opened.", () -> {
                    leaveTypes.setActive(type.id(), !type.active());
                    refreshTypes();
                }));
        toggle.addThemeVariants(type.active() ? ButtonVariant.LUMO_ERROR : ButtonVariant.LUMO_SUCCESS,
                ButtonVariant.LUMO_SMALL);
        return Rows.wrap(edit, toggle);
    }

    /**
     * One dialog for both jobs, because a type is set up from the same four figures
     * it is corrected from. The code cannot be changed once the type exists, so on
     * an edit the field is shown read-only rather than left out - the person editing
     * still needs to see which kind of leave the dialog is about.
     */
    private void openTypeEditor(LeaveTypeSummary existing) {
        TextField code = new TextField("Code");
        code.setPlaceholder("for example ML");
        code.setMaxLength(20);
        code.setWidthFull();
        TextField name = new TextField("Name");
        name.setPlaceholder("for example Medical Leave");
        name.setMaxLength(80);
        name.setWidthFull();
        IntegerField allowance = new IntegerField("Days granted for a year");
        allowance.setMin(0);
        allowance.setMax(365);
        allowance.setWidthFull();
        IntegerField longest = new IntegerField("Longest one request");
        longest.setMin(1);
        longest.setMax(365);
        longest.setWidthFull();
        longest.setHelperText("Counted days in a single request. Leave empty for no limit, which is"
                + " what casual leave does.");
        Checkbox document = new Checkbox("A request has to quote its certificate or sanction order");
        Checkbox compensatory = new Checkbox("Approving as compensatory is offered for this kind");

        Dialog dialog = new Dialog();
        if (existing == null) {
            dialog.setHeaderTitle("Add a kind of leave");
            compensatory.setValue(true);
        } else {
            dialog.setHeaderTitle("Change %s (%s)".formatted(existing.name(), existing.code()));
            code.setValue(existing.code());
            code.setReadOnly(true);
            code.setHelperText("A code is never edited afterwards: it is what a signed sheet carries and"
                    + " what a balance row is keyed by. Close this kind and open another instead.");
            name.setValue(existing.name());
            allowance.setValue(existing.annualAllowance());
            longest.setValue(existing.maxContinuousDays());
            document.setValue(existing.documentRequired());
            compensatory.setValue(existing.allowsCompensatory());
        }
        dialog.add(code, name, allowance, longest, document, compensatory);

        Button cancel = new Button("Cancel", event -> dialog.close());
        cancel.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Button save = new Button(existing == null ? "Open this kind of leave" : "Save changes", event -> {
            dialog.close();
            Feedback.run(existing == null ? "Kind of leave opened." : "Kind of leave changed.", () -> {
                if (existing == null) {
                    leaveTypes.create(code.getValue(), name.getValue(), allowance.getValue(), longest.getValue(),
                            document.getValue(), compensatory.getValue());
                } else {
                    leaveTypes.update(existing.id(), name.getValue(), allowance.getValue(), longest.getValue(),
                            document.getValue(), compensatory.getValue());
                }
                refreshTypes();
            });
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(cancel, save);
        dialog.open();
    }

    private Button balancesButton(EmployeeSummary employee) {
        return new Button("Balances", event -> {
            selected = employee;
            balanceNote.setText("Balances of %s %s (%s)."
                    .formatted(employee.employeeNo(), employee.fullName(), employee.departmentName()));
            refreshBalances();
        });
    }

    private Button adjustButton(BalanceSummary balance) {
        Button adjust = new Button("Correct", event -> openCorrection(balance));
        adjust.addThemeVariants(ButtonVariant.LUMO_SMALL);
        return adjust;
    }

    /**
     * The correction is opened from the row it changes, so the year, the type and
     * the days already used are on screen while the number is typed.
     */
    private void openCorrection(BalanceSummary balance) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Correct the %s allowance of %s for %d".formatted(
                balance.leaveTypeName(), balance.employeeName(), balance.year()));
        IntegerField granted = new IntegerField("Days granted for the year");
        granted.setMin(0);
        granted.setMax(365);
        granted.setValue(balance.allocated());
        granted.setHelperText("%d day(s) already used, so this cannot be lower than %d."
                .formatted(balance.used(), balance.used()));
        TextArea why = new TextArea("Reason");
        why.setRequiredIndicatorVisible(true);
        why.setWidthFull();
        why.setPlaceholder("for example HR order 12/2026: transferred in with 3 days already spent");
        dialog.add(granted, why);

        Button cancel = new Button("Cancel", event -> dialog.close());
        cancel.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Button save = new Button("Save correction", event -> {
            Integer value = granted.getValue();
            if (value == null) {
                Feedback.error("Type the number of days granted.");
                return;
            }
            String reason = why.getValue();
            dialog.close();
            Feedback.run("Balance corrected.", () -> {
                balances.adjust(selected.id(), balance.leaveTypeCode(), balance.year(), value, reason);
                refreshBalances();
            });
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(cancel, save);
        dialog.open();
    }

    private void refreshHolidays() {
        try {
            holidayGrid.setItems(holidays.list(year.getValue()));
        } catch (RuntimeException exception) {
            Feedback.error("Could not load the holiday calendar.");
        }
    }

    private void refreshTypes() {
        try {
            typeGrid.setItems(leaveTypes.list());
        } catch (RuntimeException exception) {
            Feedback.error("Could not load the kinds of leave.");
        }
    }

    private void refreshStaff() {
        try {
            List<EmployeeSummary> found = employees.search(staffSearch.getValue(), null);
            staffGrid.setItems(found);
            staffNote.setVisible(found.size() >= EmployeeAdminService.SEARCH_LIMIT);
        } catch (RuntimeException exception) {
            Feedback.error("Could not search the staff records.");
        }
    }

    private void refreshBalances() {
        if (selected == null) {
            return;
        }
        try {
            balanceGrid.setItems(balances.forEmployee(selected.id()));
        } catch (RuntimeException exception) {
            Feedback.error("Could not load the balances.");
        }
    }

    private static VerticalLayout section(String title, Component... parts) {
        Component[] children = Stream.concat(Stream.of(new H3(title)), Stream.of(parts))
                .toArray(Component[]::new);
        VerticalLayout card = new VerticalLayout(children);
        card.addClassName("app-card");
        card.setPadding(false);
        card.setWidthFull();
        return card;
    }
}
