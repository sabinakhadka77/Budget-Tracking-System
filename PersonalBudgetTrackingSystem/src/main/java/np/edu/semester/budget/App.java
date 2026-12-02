package np.edu.semester.budget;

import np.edu.semester.budget.exception.DataAccessException;
import np.edu.semester.budget.ui.LoginFrame;
import np.edu.semester.budget.ui.MainFrame;
import np.edu.semester.budget.ui.Ui;
import np.edu.semester.budget.util.ConfigLoader;
import np.edu.semester.budget.util.Database;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/** Entry point: log in, then show the main window; logging out returns to the login screen. */
public final class App {

    private static final Logger LOG = Logger.getLogger(App.class.getName());

    private App() {
    }

    public static void main(String[] args) {
        configureLogging();
        SwingUtilities.invokeLater(App::start);
    }

    private static void start() {
        Ui.installLookAndFeel();
        AppContext ctx;
        try {
            Database database = new Database(ConfigLoader.load());
            database.verify();
            ctx = AppContext.jdbc(database);
        } catch (DataAccessException e) {
            LOG.log(Level.SEVERE, "Startup failed", e);
            JOptionPane.showMessageDialog(null, e.getMessage(),
                    "Cannot start", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
            return;
        }
        showLogin(ctx);
    }

    private static void showLogin(AppContext ctx) {
        new LoginFrame(ctx, () -> {
            MainFrame main = new MainFrame(ctx, () -> showLogin(ctx));
            main.setVisible(true);
            main.start();
        }).setVisible(true);
    }

    private static void configureLogging() {
        try {
            FileHandler file = new FileHandler("budget.log", 1_000_000, 2, true);
            file.setFormatter(new SimpleFormatter());
            Logger root = Logger.getLogger("");
            root.addHandler(file);
            root.setLevel(Level.INFO);
        } catch (IOException | SecurityException e) {
            System.err.println("Could not open budget.log: " + e.getMessage());
        }
    }
}
