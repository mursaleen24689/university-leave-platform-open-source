-- A leave type starts carrying its own rules instead of borrowing casual leave's.
--
-- Until now the table held a name and an annual allowance, and every rule that is
-- not those two things lived in LeaveService, which asked the database for the code
-- 'CL' by name and applied the casual-leave process to whatever came back. That was
-- honest while casual leave was the only type the platform offered. It stops being
-- honest the moment an administrator adds a second one: a medical certificate has a
-- different shape from a casual day, a request for thirty days of one is routine and
-- of the other is not, and "approve as compensatory" - the answer to duty on a
-- holiday - is a thing that only makes sense for a type an employee is owed.
--
-- So the three rules that actually differ between types become columns, and the code
-- that enforces them stops naming a type at all. Adding a fourth type, or changing a
-- cap, is then an administrator's action on the Administration screen like every
-- other piece of configuration - docs/ROADMAP.md principle 5, departments are data,
-- applies to leave types for the same reason.
--
-- The defaults are chosen so that the seeded casual leave row behaves exactly as it
-- did before this file ran: no length cap (the earlier application has none, and the platform copied
-- that), no certificate demanded, compensatory approval allowed. The existing row
-- picks these up without an UPDATE, so a database that already holds requests is not
-- silently re-governed by a rule nobody applied for.
--
-- What is deliberately not here: the allowance figures for medical, annual, hajj,
-- maternity or study leave. The application this platform replaces - the specification this
-- platform was built from - has no such types either, so there is nothing to copy,
-- and a number invented here would end up printed on a signed sheet. Each type is
-- added when the office confirms its days, which it now does itself on Leave setup
-- beside the holiday calendar (docs/ADMIN-GUIDE.md), so no insert is needed and no
-- developer stands between a confirmed rule and the requests it governs.
--
-- What a report does with these columns: the staff summary, the monthly attendance
-- sheet and the printed leave record state one kind of leave's balance figures at a
-- time and name that kind in the column, so a sheet never adds up one allowance and
-- calls it the year. The day marks and day counts cover every kind. A kind the office
-- closes stays reportable, because the year spent under it was spent under it.
-- docs/LEAVE-RULES.md states the same rule.

ALTER TABLE leave_type ADD (
    max_continuous_days NUMBER(4),
    document_required   NUMBER(1)   DEFAULT 0 NOT NULL,
    allows_compensatory NUMBER(1)   DEFAULT 1 NOT NULL
);

ALTER TABLE leave_type ADD (
    CONSTRAINT ck_leave_type_max_days CHECK (max_continuous_days IS NULL OR max_continuous_days > 0),
    CONSTRAINT ck_leave_type_document CHECK (document_required IN (0, 1)),
    CONSTRAINT ck_leave_type_compensatory CHECK (allows_compensatory IN (0, 1))
);

COMMENT ON COLUMN leave_type.max_continuous_days IS
    'Longest single request, in counted leave days. Null means no cap; a cap is a rule about one request, not about the year, which annual_allowance already holds.';
COMMENT ON COLUMN leave_type.document_required IS
    '1 when a request of this type has to quote a supporting document - a medical certificate, a leave sanction order - before it may be filed.';
COMMENT ON COLUMN leave_type.allows_compensatory IS
    '0 for a type the employee is owed regardless of duty performed, where approving without spending days would grant the same time twice.';

-- The reference the applicant quotes when a type demands one. Not a file: the
-- platform stores no documents, and a certificate that stays on paper in a
-- department office still has a number worth recording against the request, which
-- is what an approver reads before signing. Attachment upload stays unbuilt and is
-- listed as such in docs/LEAVE-RULES.md.

ALTER TABLE leave_application ADD (
    document_reference VARCHAR2(120 CHAR)
);

COMMENT ON COLUMN leave_application.document_reference IS
    'The supporting document the applicant quoted, when their leave type demands one. Free text by design: certificate numbers are written by hospitals, not by this database.';
