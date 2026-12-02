package np.edu.semester.budget.model;

/** NORMAL below 80% of the limit, WARNING from 80% up to and including 100%, EXCEEDED above 100%. */
public enum BudgetStatus {
    NORMAL("On track"),
    WARNING("Approaching limit"),
    EXCEEDED("Limit exceeded");

    private final String label;

    BudgetStatus(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
