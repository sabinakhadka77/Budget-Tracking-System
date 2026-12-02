package np.edu.semester.budget.model;

import java.util.List;

/** Rows matching a report filter plus totals computed from exactly those rows. */
public record ReportData(List<Transaction> rows, Summary summary) {
}
