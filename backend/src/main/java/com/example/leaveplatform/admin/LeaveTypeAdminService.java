package com.example.leaveplatform.admin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import com.example.leaveplatform.audit.AuditAction;
import com.example.leaveplatform.audit.AuditService;
import com.example.leaveplatform.leave.LeaveApplicationRepository;
import com.example.leaveplatform.leave.LeaveBalanceRepository;
import com.example.leaveplatform.leave.LeaveType;
import com.example.leaveplatform.leave.LeaveTypeRepository;

/**
 * The kinds of leave, and the rules each one carries. Before this screen existed
 * a second type was a row somebody inserted in the database, which is the one
 * configuration task this platform should not need a developer for -
 * docs/ROADMAP.md principle 5, the same reasoning that made departments data.
 *
 * <p>Two things are deliberately not offered:
 *
 * <ul>
 *   <li><b>Renaming the code.</b> It is what an approver reads on a signed sheet,
 *       what a balance row is keyed by and what a report counts, so a corrected
 *       spelling means closing one type and opening another rather than editing
 *       the record of a request already decided.</li>
 *   <li><b>Deleting.</b> Requests and balances point at the type, and a register
 *       that lost the rows of a withdrawn kind of leave would be a register that
 *       tells half the story. Closing a type stops new requests only.</li>
 * </ul>
 *
 * <p>Changing a rule does not re-govern what is already on record: a request keeps
 * the days counted when it was submitted, and a balance row keeps the figures it
 * was allocated - including after an allowance changes, which reaches the rows
 * created from then on. One person's corrected year is the balance list's job.
 */
@Service
public class LeaveTypeAdminService {

    /** A code is typed by hand onto paper, so it stays short and unmistakable. */
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9-]{1,19}");

    private static final int NAME_MAX = 80;
    private static final int ALLOWANCE_MAX = 365;

    private final LeaveTypeRepository types;
    private final LeaveApplicationRepository applications;
    private final LeaveBalanceRepository balances;
    private final AuditService audit;

    public LeaveTypeAdminService(LeaveTypeRepository types, LeaveApplicationRepository applications,
            LeaveBalanceRepository balances, AuditService audit) {
        this.types = types;
        this.applications = applications;
        this.balances = balances;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<LeaveTypeSummary> list() {
        return types.findAllByOrderByCodeAsc().stream().map(this::toSummary).toList();
    }

    @Transactional
    public LeaveTypeSummary create(String code, String name, Integer annualAllowance, Integer maxContinuousDays,
            boolean documentRequired, boolean allowsCompensatory) {
        String normalized = code(code);
        if (types.existsByCode(normalized)) {
            throw new AdminException("A kind of leave called " + normalized + " already exists,"
                    + " closed ones included. Give it a different code rather than reuse that one.");
        }
        LeaveType type = types.save(new LeaveType(normalized, name(name), allowance(annualAllowance),
                longest(maxContinuousDays), documentRequired, allowsCompensatory));
        LeaveTypeSummary created = toSummary(type);
        audit.record(AuditAction.LEAVE_TYPE_CREATED, "LEAVE_TYPE", created.id(),
                "Opened " + created.code() + " (" + created.name() + "): " + rulesOf(created) + ".");
        return created;
    }

    /**
     * Everything about a type except its code, which is the one figure the screen
     * shows without an editor beside it.
     */
    @Transactional
    public LeaveTypeSummary update(Long id, String name, Integer annualAllowance, Integer maxContinuousDays,
            boolean documentRequired, boolean allowsCompensatory) {
        LeaveType type = type(id);
        String newName = name(name);
        int newAllowance = allowance(annualAllowance);
        Integer newLongest = longest(maxContinuousDays);

        List<String> changed = new ArrayList<>();
        if (!type.getName().equals(newName)) {
            changed.add("name from " + type.getName() + " to " + newName);
            type.rename(newName);
        }
        if (type.getAnnualAllowance() != newAllowance) {
            changed.add("allowance from " + type.getAnnualAllowance() + " to " + newAllowance + " day(s) a year");
            type.changeAllowanceTo(newAllowance);
        }
        boolean sameLongest = type.getMaxContinuousDays() == null
                ? newLongest == null
                : type.getMaxContinuousDays().equals(newLongest);
        if (!sameLongest) {
            changed.add("longest one request from " + spelled(type.getMaxContinuousDays())
                    + " to " + spelled(newLongest));
        }
        if (type.isDocumentRequired() != documentRequired) {
            changed.add("a supporting document " + (documentRequired ? "is now quoted on every request"
                    : "is no longer asked for"));
        }
        if (type.allowsCompensatory() != allowsCompensatory) {
            changed.add("compensatory approval " + (allowsCompensatory ? "is offered again" : "is withdrawn"));
        }
        if (changed.isEmpty()) {
            throw new AdminException("Nothing changed: that is already how " + type.getCode() + " is set up.");
        }
        type.changeRules(newLongest, documentRequired, allowsCompensatory);
        String detail = "Changed " + type.getCode() + ": " + String.join("; ", changed)
                + ". Requests already made keep their days and balance rows keep their figures.";
        audit.record(AuditAction.LEAVE_TYPE_UPDATED, "LEAVE_TYPE", type.getId(), detail);
        return toSummary(type);
    }

    @Transactional
    public LeaveTypeSummary setActive(Long id, boolean active) {
        LeaveType type = type(id);
        if (type.isActive() == active) {
            throw new AdminException(type.getCode() + " is already " + (active ? "open" : "closed") + ".");
        }
        if (active) {
            type.activate();
        } else {
            type.deactivate();
        }
        long standing = applications.countByLeaveTypeId(type.getId());
        audit.record(active ? AuditAction.LEAVE_TYPE_ACTIVATED : AuditAction.LEAVE_TYPE_DEACTIVATED,
                "LEAVE_TYPE", type.getId(),
                (active ? "Reopened " : "Closed ") + type.getCode() + " (" + type.getName() + ")."
                        + (active ? "" : " It keeps its " + standing + " request(s) on the register; nobody can"
                                + " ask for a new one of this kind."));
        return toSummary(type);
    }

    private LeaveType type(Long id) {
        return types.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no such kind of leave."));
    }

    private LeaveTypeSummary toSummary(LeaveType type) {
        return new LeaveTypeSummary(type.getId(), type.getCode(), type.getName(), type.getAnnualAllowance(),
                type.getMaxContinuousDays(), type.isDocumentRequired(), type.allowsCompensatory(), type.isActive(),
                applications.countByLeaveTypeId(type.getId()), balances.countByLeaveTypeId(type.getId()));
    }

    /** The three rules in the words a person reads, so one sentence serves the audit trail and the screen. */
    public static String rulesOf(LeaveTypeSummary type) {
        return type.annualAllowance() + " day(s) a year; a request is"
                + (type.maxContinuousDays() == null ? " not capped" : " at most " + type.maxContinuousDays() + " day(s)")
                + "; a document" + (type.documentRequired() ? " must be quoted" : " need not be quoted")
                + "; compensatory approval " + (type.allowsCompensatory() ? "is offered" : "is not offered");
    }

    private static String spelled(Integer longest) {
        return longest == null ? "no limit" : longest + " day(s)";
    }

    private static String code(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new AdminException("Give the kind of leave a short code, for example ML.");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(normalized).matches()) {
            throw new AdminException("A leave type code is 2-20 letters, digits or hyphens and starts with a letter.");
        }
        return normalized;
    }

    private static String name(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new AdminException("Give the kind of leave a name, for example Medical Leave.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > NAME_MAX) {
            throw new AdminException("The name must be " + NAME_MAX + " characters or fewer.");
        }
        return trimmed;
    }

    private static int allowance(Integer raw) {
        if (raw == null) {
            throw new AdminException("Type the days this kind of leave grants for a year.");
        }
        if (raw < 0 || raw > ALLOWANCE_MAX) {
            throw new AdminException("The days granted for a year must be between 0 and " + ALLOWANCE_MAX + ".");
        }
        return raw;
    }

    /**
     * Empty means the type sets no limit, which is a rule worth having rather than
     * a missing value: casual leave has always meant that, and a screen that sent
     * zero would cap every request at nothing.
     */
    private static Integer longest(Integer raw) {
        if (raw == null) {
            return null;
        }
        if (raw < 1 || raw > ALLOWANCE_MAX) {
            throw new AdminException("The longest one request must be between 1 and " + ALLOWANCE_MAX
                    + " days, or left empty for no limit.");
        }
        return raw;
    }
}
