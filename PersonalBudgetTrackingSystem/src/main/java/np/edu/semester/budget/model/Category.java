package np.edu.semester.budget.model;

public record Category(int id, int userId, String name, TransactionType type, boolean archived) {
    @Override
    public String toString() {
        return archived ? name + " (archived)" : name;
    }
}
