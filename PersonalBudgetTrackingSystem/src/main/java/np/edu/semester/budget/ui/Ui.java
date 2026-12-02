package np.edu.semester.budget.ui;

import np.edu.semester.budget.exception.AuthenticationException;
import np.edu.semester.budget.exception.DataAccessException;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.BudgetStatus;
import np.edu.semester.budget.model.BudgetUsage;
import np.edu.semester.budget.model.SaveResult;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Small shared helpers for the Swing layer: background work, error dialogs, colours. */
public final class Ui {

    private static final Logger LOG = Logger.getLogger(Ui.class.getName());

    public static final Color GOOD = new Color(0x1B7F4B);
    public static final Color WARN = new Color(0xB26A00);
    public static final Color BAD = new Color(0xB3261E);
    public static final Color MUTED = new Color(0x5F6368);

    private Ui() {
    }

    public static void installLookAndFeel() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    return;
                }
            }
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Could not set look and feel", e);
        }
    }

    /**
     * Runs {@code work} off the Event Dispatch Thread (so the window never freezes during a database call)
     * and passes the result to {@code onSuccess} back on the EDT. Failures become a friendly dialog.
     */
    public static <T> void background(Component parent, Supplier<T> work, Consumer<T> onSuccess) {
        background(parent, work, onSuccess, null);
    }

    public static <T> void background(Component parent, Supplier<T> work, Consumer<T> onSuccess, Runnable onFailure) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() {
                return work.get();
            }

            @Override
            protected void done() {
                T result;
                try {
                    result = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException e) {
                    error(parent, e.getCause());
                    if (onFailure != null) {
                        onFailure.run();
                    }
                    return;
                }
                try {
                    onSuccess.accept(result);
                } catch (RuntimeException e) {
                    error(parent, e);
                }
            }
        }.execute();
    }

    /** Shows a user-safe message; technical details of unexpected failures go to the log only. */
    public static void error(Component parent, Throwable t) {
        String message;
        int type;
        if (t instanceof ValidationException || t instanceof AuthenticationException) {
            message = t.getMessage();
            type = JOptionPane.WARNING_MESSAGE;
        } else if (t instanceof DataAccessException) {
            message = t.getMessage();
            type = JOptionPane.ERROR_MESSAGE;
        } else {
            LOG.log(Level.SEVERE, "Unexpected error", t);
            message = "Something unexpected went wrong. The details were written to budget.log.";
            type = JOptionPane.ERROR_MESSAGE;
        }
        JOptionPane.showMessageDialog(parent, wrap(message), type == JOptionPane.WARNING_MESSAGE ? "Please check" : "Error", type);
    }

    public static void info(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, wrap(message), title, JOptionPane.INFORMATION_MESSAGE);
    }

    public static boolean confirm(Component parent, String title, String message) {
        return JOptionPane.showConfirmDialog(parent, wrap(message), title, JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
    }

    /** Tells the user which budgets a just-saved expense pushed to WARNING or EXCEEDED. */
    public static void showAlerts(Component parent, SaveResult result) {
        if (result == null || result.alerts().isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        boolean exceeded = false;
        for (BudgetUsage u : result.alerts()) {
            exceeded |= u.status() == BudgetStatus.EXCEEDED;
            sb.append("• ").append(u.label()).append(": ").append(u.percent()).append("% used – ")
                    .append(u.status()).append('\n');
        }
        JOptionPane.showMessageDialog(parent, wrap("Budget alert\n\n" + sb.toString().trim()),
                exceeded ? "Budget exceeded" : "Budget warning",
                exceeded ? JOptionPane.ERROR_MESSAGE : JOptionPane.WARNING_MESSAGE);
    }

    public static Color statusColor(BudgetStatus status) {
        return switch (status) {
            case NORMAL -> GOOD;
            case WARNING -> WARN;
            case EXCEEDED -> BAD;
        };
    }

    public static JLabel title(String text) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 20f));
        return l;
    }

    public static JLabel muted(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(MUTED);
        return l;
    }

    public static JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> action.run());
        return b;
    }

    /** Wraps long text so dialogs do not become one very wide line. */
    static String wrap(String text) {
        String html = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
        return "<html><body style='width:340px'>" + html + "</body></html>";
    }
}
