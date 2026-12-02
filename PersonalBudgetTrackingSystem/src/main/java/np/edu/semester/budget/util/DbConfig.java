package np.edu.semester.budget.util;

/** Database connection settings. The password is deliberately left out of toString(). */
public record DbConfig(String url, String user, String password, int poolSize) {
    @Override
    public String toString() {
        return "DbConfig[url=" + url + ", user=" + user + ", poolSize=" + poolSize + "]";
    }
}
