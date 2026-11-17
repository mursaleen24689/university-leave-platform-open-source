# Leave rules

The rules below were taken from the single-department leave application this
platform replaces, on 2026-10-30, so that staff meet the same process here.
Where the new platform deliberately differs, the difference is stated.

## Leave type and allowance

- One type is seeded: **Casual Leave**, code `CL`, 25 days per employee per
  calendar year (`leave_type.annual_allowance`).
- Every type carries its own rules, so a second kind of leave is something the
  office opens on **Leave setup**, not code nobody has written (`V021`):
  - `max_continuous_days` - the longest one request may be. Null means no cap;
    casual leave has none, as the earlier application had none.
  - `document_required` - a request of this type cannot be filed without quoting
    its certificate or sanction order. What is quoted is a reference
    (`leave_application.document_reference`), not a file; the platform stores no
    documents.
  - `allows_compensatory` - whether the type can be granted without spending
    days. Duty on a holiday is repaid in the kind of leave a person would
    otherwise have taken; granting a type they are owed anyway that way would
    give the same time twice.
- An applicant chooses the kind of leave; the server refuses a code that is not
  an open type, and a request that breaks the type's own rules, before anything
  is written.
- On **Leave setup** the office opens a kind of leave with its code, name, days for
  a year and the three rules above, changes those figures afterwards, and closes a
  type to take it off the apply screen. Two things are deliberately not offered:
  a **code is never edited** afterwards, because it is what an approver reads on a
  signed sheet and what a balance row is keyed by (close the type and open another
  instead), and a type is **never deleted**, because a register that lost the rows
  of a withdrawn kind of leave would tell half the story.
- Changing a type changes what happens from then on, not what was already decided.
  A new allowance reaches the balance rows created after the change; a year already
  written keeps its figures, and one person's corrected year is the balance
  correction on the same screen. A request keeps the days the server counted when it
  was filed, exactly as a calendar change leaves past counts alone. Every one of
  these edits is an audit row naming the figures it moved.
- A balance row is created the first time an employee needs it and allocated the
  type's allowance for that year. The earlier application created the row when the account was made;
  the new platform creates it on demand, which needs no back-fill for imports.
  A central administrator can also create or correct a row for one employee, one
  type and one year from **Leave setup**, and a reason for the change is
  mandatory there.

## Counting days

- The range is inclusive of both dates.
- A day is counted unless it is a public holiday that falls on Monday to Friday.
  Weekends are counted as leave days, exactly as before. The holidays
  themselves are the `public_holiday` rows maintained on **Leave setup**; there
  is no hard-coded list, and a university-wide calendar applies to every
  department.
- The server computes the day count; the browser never sends it. (The earlier application accepted a
  number from the browser and compares it with its own count.)
- Holiday-only ranges (count 0) are refused with a clear message; a day off that
  was never a leave day is not a request. Duty on such a day is covered by
  approving a real request as compensatory, which grants the time without
  deducting it.
- A request that overlaps an existing pending or approved request is refused.

## Approval

| Who | When |
| --- | --- |
| The employee | Submits for themselves only. |
| The employee's assigned supervisor (`employee.supervisor_employee_id`) | Recommends or rejects first, when one is assigned. |
| An HOD of the employee's department | Gives the final decision. |
| Central administrator | May give the final decision for any department. |
| A delegatee - the colleague a window names | Recommends or decides, as themself, for the days a `DELEGATION` window covers: the recommending of the delegator's own staff, or the decisions of the department fixed into a final-decision window. See `delegation/` and ADR-018. |

- An HOD's own request skips the supervisor step, as the earlier application did.
- Statuses: `PENDING_SUPERVISOR` → `PENDING` → `APPROVED` or `REJECTED`. The
  applicant can pull a request out of either waiting state, which sets
  `WITHDRAWN`.
- Only the assigned supervisor can act on `PENDING_SUPERVISOR`; only an HOD of
  the applicant's department (or a central administrator) can act on `PENDING`.
- A dated window is the one exception to those two names, and the queues and
  the buttons ask the same question of the same service, so a row a person can
  see is a row they can act on: a request whose supervisor handed their
  recommending over appears in the colleague's queue while the window covers
  today, and the same is true of a department's decisions under a
  final-decision window. Outside those hours the window grants nothing -
  expiry is a comparison of dates, not a flag somebody has to clear - and an
  action taken under a window is recorded as the colleague's own, with
  "acting for &lt;name&gt;, DL-xxxxxx" beside it and a notice to the delegator.
- A decision is refused if the status changed in the meantime, so two people
  cannot decide the same request.
- Approval deducts the days from that year's balance **of the requested type** in
  the same transaction and is refused when the balance is short, exactly as the
  application this platform replaces refused it.
- **Compensatory approval** grants the leave and deducts nothing. This is what
  The earlier schema recorded as `isCompensated` on the same decision screen, and it is what a
  department head uses when the days were earned back by duty on a holiday or
  weekend. The request is marked `compensated`, so a report can tell the two
  kinds of approval apart, and the audit entry says the balance was not touched.
  It is offered only for a type whose `allows_compensatory` is set: the button is
  absent from the queue for the others, and the service refuses the decision
  whoever asks, so a screen cannot promise what the rules would not grant.
- **Withdrawal** is the applicant's own action, allowed only while the request
  is still waiting. The earlier system deleted the row; here it is kept with status
  `WITHDRAWN` because the audit trail and the leave register have to show that
  the request existed. Nothing is deducted, since days are only spent on
  approval, and a withdrawn request no longer blocks an overlapping new request.

## Balance

- Stored as `allocated` and `used`; remaining is always `allocated - used` and is
  never stored twice (an earlier design stored `remaining`, which could drift from `used`).
- The year is taken from the start date. A request that spans 31 December is
  counted wholly against the start year, as the earlier application did.
- Only approval changes a balance, and a compensatory approval does not change
  it either. A rejected or withdrawn request changes nothing.

## Screens and endpoints

| Screen | Route | Shows |
| --- | --- | --- |
| My leave | `/leave` | This year's standing in every open kind of leave, a request form that asks which kind and states that kind's own limit, the employee's own requests and a withdraw action on the ones still waiting; a period and a status narrow the list |
| Approvals | `/approvals` | Requests waiting for the signed-in supervisor, and requests waiting for the employee's HOD or a central administrator, each row naming its kind of leave and the document quoted on it, with approve, approve-as-compensatory (only where the type allows it) and reject actions; a period narrows both queues |
| Leave setup | `/leave-config` | The public holiday calendar for a year, the kinds of leave with the rules each one carries - opened, changed and closed here - and one employee's balance rows with a correction dialog that requires a reason (central administrator only) |

The same actions are available as JSON: `GET /api/v1/leave/balance` (one entry per
open type, with that type's allowance, use and rules),
`GET /api/v1/leave/applications`,
`POST /api/v1/leave/applications` (body fields `leaveTypeCode` and, when the type
asks for one, `documentReference`),
`GET /api/v1/leave/approvals`,
`POST /api/v1/leave/applications/{id}/supervisor`,
`POST /api/v1/leave/applications/{id}/decision` (body field `compensate` for the
no-deduction approval) and
`POST /api/v1/leave/applications/{id}/withdraw`. On the administration side:
`GET /api/v1/admin/holidays?year=`, `POST /api/v1/admin/holidays`,
`DELETE /api/v1/admin/holidays/{id}`,
`GET /api/v1/admin/leave-types` (every type, closed ones included),
`POST /api/v1/admin/leave-types`, `PUT /api/v1/admin/leave-types/{id}` (name, allowance
and rules - a code is not in the body because it does not change),
`PUT /api/v1/admin/leave-types/{id}/active`,
`GET /api/v1/admin/employees/{id}/balances` and
`PUT /api/v1/admin/employees/{id}/balances`. The browser sends dates and the name
of the type only; the day count in the answer is the server's own.

### Narrowing a list

- `GET /api/v1/leave/applications?from=&to=&status=` and
  `GET /api/v1/leave/approvals?from=&to=`. Every part is optional and a blank one
  means "any"; `from` or `to` alone is a half-open period, and a period whose
  last day falls before its first day is refused with 400 rather than answered
  with an empty list that looks like "nothing happened".
- A request belongs to a period when it **overlaps** it, so leave from 30 June to
  3 July still appears in a July search. Matching only the first day would hide
  days a department is actually missing without anyone on it knowing.
- Both approval queues only ever hold waiting requests, so that screen offers
  dates and not a status: a status there would either empty a queue or change
  nothing.
- Each list returns the newest (own requests) or the oldest-waiting (queues)
  `LeaveService.LIST_LIMIT` rows, and the screen says when the list was cut off.

### What the paper says

- Every request gets a number of its own, `LV-000123`, written by the database on
  the way in (ADR-016, `V017`). It is not the row id, it is never typed by anybody,
  and it appears on **My leave**, on both **Approvals** queues, as the first figure
  in the register and its file, on the printed form and on the printed leave
  record - so a sheet on a desk and a screen can be proved to be the same
  request.
- A form prints two to a sheet of A4 sideways, cut apart, and a print run is the
  rows ticked - at most 50 - not a whole year. An undecided request prints
  *may be / may not be* whole for the officer to tick; a decided one has the half
  the platform knows to be wrong struck through, because paper should not pretend
  the answer is still open. A department head's own leave asks the Dean (CPE), not
  their own chairman.
- The sheet is the university's **casual leave** paper - its heading, its form
  code and its two notes are printed on the form itself - so a run that contains
  a request of another kind is refused and says so, naming the number and the
  kind. That request is still on the register and on its staff member's leave
  record; only its own paper is not drawn here.
- The reason is printed only as far as the box holds - the first
  `IsoFormPage.REASON_ON_PAPER` characters, stopping at a whole word - and then
  says the rest is in the register under that number. The data keeps every word;
  only the sheet is shorter.
- A leave record is the other paper: one A4 upright sheet per person ticked on
  the staff summary, for the year on the screen, at most 50 names to a run. It
  lists every request that touches that year - approved, waiting, refused,
  withdrawn - with the days of a period counted across the days it spans, which
  is how the register and the day counter count them, so the paper's totals and
  the summary's figures cannot tell two stories. Nothing that was written as a
  reason appears on it, and its granted / spent / left line is stamped with the
  day the page was printed rather than presented as the state of 31 December: the
  platform can only speak for today.

## Not built in this slice

- Comp-off for duty on a public holiday that is never a leave request. The earlier application let
  a zero-day request be marked compensated; here a request that contains only
  holidays is refused, so compensatory approval only covers real requests.
- Half days; whole days only, as before.
- A **screen** for adding a leave type or changing its rules **is built** (the
  middle card on Leave setup), so this is no longer a database task. What is still
  not built around it: a kind of leave is university-wide, like the holiday
  calendar - there are no types one faculty offers and another does not, and no
  allowance that differs by department - and a code cannot be edited or a type
  removed, by design (see above).
- The **figures** themselves. Nothing in this platform may invent a type's days:
  casual leave's 25 were copied from the earlier application, and medical, annual, hajj, maternity and
  study leave have no allowance recorded anywhere here, because those numbers are
  HR's to confirm. A guessed number opened on the screen ends up measured against a
  signed sheet.
- **Reports that name the kind of leave they count are built** - the gap that used
  to sit here. The leave register lists every kind, the attendance sheet marks each
  day with the code of the type approved, and the balance figures say whose
  allowance they add up: the staff summary and the monthly sheet take a kind of
  leave beside the year and head their granted / used / left columns with that
  kind, and the printed leave record gives each kind its own line and names the
  kind on every request row. A day count that covers all kinds is labelled as one,
  and a year that spans several kinds says so in its totals. A kind the office
  closes stays reportable, because the year spent under it was spent under it.
  What is deliberately not offered is a column that adds two allowances together -
  a sheet that cannot be traced back to one type's rule is a sheet nobody should
  sign.
- Attachments, email notices, and the yearly reset job (the allowance is per
  year, so a new year starts from the type's allowance automatically).
