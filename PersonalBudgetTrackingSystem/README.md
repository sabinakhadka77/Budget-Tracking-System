# Personal Budget Tracking System

Java 21 · Swing · MySQL 8 · JDBC · Maven · JUnit 5

A multi-user desktop app for recording income and expenses, setting monthly budgets with alerts, tracking
savings goals, scheduling recurring items and exporting reports. It is a personal budgeting tool: it records
what the user types in and never connects to a bank.

## Run it (NetBeans)

1. Install JDK 21, NetBeans and MySQL 8.
2. Run `database/schema.sql` in MySQL Workbench (it creates the `personal_budget` database).
   If you used the earlier starter ZIP, run `DROP DATABASE personal_budget;` first.
3. Copy `db.properties.example` to `db.properties` (next to `pom.xml`) and set `db.password`.
   The file is git-ignored. `BUDGET_DB_URL`, `BUDGET_DB_USER`, `BUDGET_DB_PASSWORD` environment variables override it.
4. File → Open Project → select this folder. Let Maven download dependencies.
5. Right-click the project → Clean and Build, then Run (main class `np.edu.semester.budget.App`).

Command line: `mvn test`, then `mvn package` and `java -jar target/personal-budget-tracker-1.0.0.jar`
(run from the folder that holds `db.properties`).

A log is written to `budget.log` in the working folder. Technical errors go there; dialogs show plain-language messages.

## Architecture

```
ui  ──►  service  ──►  dao (interfaces)  ◄──  dao.jdbc (MySQL)
 │          │                                      │
 └──────────┴────────  model, util, exception  ────┘
```

* **ui**: Swing screens. Input capture and rendering only; database work runs in `SwingWorker`s, never on the Event Dispatch Thread. No SQL here.
* **service**: every business rule (validation, budget thresholds, atomic contributions, recurring catch-up, lockout, audit). Depends on DAO *interfaces* and `TransactionRunner` only.
* **dao / dao.jdbc**: the only code that touches JDBC. Prepared statements everywhere; every method takes `userId` and every query filters on it, so one user can never reach another's rows.
* **model**: immutable records and enums using `BigDecimal` and `LocalDate`.
* **util**: `MoneyUtil` (BigDecimal, scale 2, HALF_UP), `PasswordUtil` (PBKDF2-HMAC-SHA256, per-user salt, 600,000 iterations, constant-time compare), `ConnectionPool`, `ConfigLoader`, `CsvExporter`, `SessionContext`, `Validator`.
* `AppContext` is the composition root. Tests build the same object graph on in-memory DAOs.

## Features

Register / log in / log out · dashboard with balance, budget meters, expense pie chart and 6-month bar chart ·
add, edit, delete, search and filter transactions · categories (defaults seeded, unique per user and type,
archive or merge instead of deleting used ones) · overall and per-category monthly budgets with NORMAL (<80%),
WARNING (80–100%) and EXCEEDED (>100%) alerts · savings goals with atomic contributions and optional linked
expense · recurring income/expenses generated at login, including ones missed while offline · reports by date,
type, category and text with CSV export · profile and password change · audit log · login lockout (5 wrong
passwords → 5 minutes) · 15-minute idle sign-out.

## Tests

`mvn test` runs JUnit 5 unit tests against in-memory DAOs (no database needed): budget thresholds at 79.99 / 80 /
100 / 100.01 %, ownership isolation between users, rollback when a contribution fails halfway, lockout, recurring
month-end dates, report totals, CSV escaping, money parsing and more.

`JdbcIntegrationTest` runs the same rules against a real MySQL schema. It is skipped unless you point it at a
**scratch** database (it deletes its own test users only):

```
set BUDGET_TEST_DB_URL=jdbc:mysql://localhost:3306/personal_budget_test?useSSL=false&allowPublicKeyRetrieval=true
set BUDGET_TEST_DB_USER=root
set BUDGET_TEST_DB_PASSWORD=your_password
```

Create that database first by running `schema.sql` after changing the database name at the top.

## Manual test checklist for the demo

| Test | Expected |
|---|---|
| Register with a valid email | Account created, default categories appear |
| Register the same email again | Rejected |
| Wrong password 5 times | Account locked for 5 minutes |
| Add Rs. 5,000 income, Rs. 1,500 expense | Balance Rs. 3,500 |
| Add Rs. 0 or a negative amount | Rejected with a message |
| Budget Rs. 1,000, spend 800 / 1,000 / 1,000.01 | On track → Approaching → Approaching → Exceeded |
| Contribute to a goal with "also record as expense" | Goal progress rises and a Savings expense appears |
| Delete a category that has transactions | Blocked; offered archive or merge |
| Rent due while you were away | Created at next login |
| Export a report | CSV opens in Excel with the same totals |
| Log in as a second user | Sees none of the first user's data |
