package np.edu.semester.budget.util;

import np.edu.semester.budget.exception.DataAccessException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Reads database settings so nothing is hard-coded or committed to Git.
 * Order: environment variables (BUDGET_DB_URL / _USER / _PASSWORD) override values from
 * the file named by -Dbudget.config, or else ./db.properties.
 */
public final class ConfigLoader {

    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/personal_budget?useSSL=false&allowPublicKeyRetrieval=true";

    private ConfigLoader() {
    }

    public static DbConfig load() {
        Properties props = new Properties();
        String explicit = System.getProperty("budget.config");
        Path file = Path.of(explicit != null ? explicit : "db.properties");
        boolean fileFound = Files.isRegularFile(file);
        if (fileFound) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                throw new DataAccessException("The settings file " + file.toAbsolutePath() + " could not be read.", e);
            }
        }

        String url = firstNonBlank(System.getenv("BUDGET_DB_URL"), props.getProperty("db.url"));
        String user = firstNonBlank(System.getenv("BUDGET_DB_USER"), props.getProperty("db.user"));
        String password = System.getenv("BUDGET_DB_PASSWORD") != null
                ? System.getenv("BUDGET_DB_PASSWORD") : props.getProperty("db.password");

        if (!fileFound && password == null) {
            throw new DataAccessException("Database settings were not found. Copy db.properties.example to "
                    + "db.properties in " + file.toAbsolutePath().getParent()
                    + " and enter your MySQL password (or set the BUDGET_DB_PASSWORD environment variable).");
        }
        if (password == null || "change_me".equals(password)) {
            throw new DataAccessException("Please set db.password in db.properties to your MySQL password.");
        }

        int poolSize = parsePool(props.getProperty("db.poolSize"));
        return new DbConfig(url == null ? DEFAULT_URL : url, user == null ? "root" : user, password, poolSize);
    }

    private static int parsePool(String text) {
        if (text == null || text.isBlank()) {
            return 5;
        }
        try {
            return Math.max(1, Math.min(20, Integer.parseInt(text.trim())));
        } catch (NumberFormatException e) {
            return 5;
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return null;
    }
}
