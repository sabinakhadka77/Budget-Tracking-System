package np.edu.semester.budget.model;

public enum Frequency {
    WEEKLY("Weekly"),
    MONTHLY("Monthly");

    private final String label;

    Frequency(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
