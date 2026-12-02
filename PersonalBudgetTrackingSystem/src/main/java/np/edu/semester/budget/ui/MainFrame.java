package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.Timer;
import javax.swing.BorderFactory;
import java.awt.AWTEvent;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * The signed-in window: one tab per module. A tab reloads when it is selected, so figures are never stale,
 * and an idle timer signs the user out after {@link #IDLE_LIMIT} without keyboard or mouse activity.
 */
public final class MainFrame extends JFrame {

    static final Duration IDLE_LIMIT = Duration.ofMinutes(15);

    private final AppContext ctx;
    private final Runnable onLogout;
    private final JLabel who = new JLabel();
    private final JTabbedPane tabs = new JTabbedPane();
    private final List<TabPanel> panels = new ArrayList<>();
    private final AWTEventListener activity;
    private final Timer idleTimer;
    private boolean closing;

    public MainFrame(AppContext ctx, Runnable onLogout) {
        super("Personal Budget Tracker");
        this.ctx = ctx;
        this.onLogout = onLogout;
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                if (Ui.confirm(MainFrame.this, "Exit", "Sign out and exit the application?")) {
                    close();
                    ctx.close();
                    System.exit(0);
                }
            }
        });

        addTab("Dashboard", new DashboardPanel(ctx));
        addTab("Transactions", new TransactionsPanel(ctx));
        addTab("Categories", new CategoriesPanel(ctx));
        addTab("Budgets", new BudgetsPanel(ctx));
        addTab("Savings Goals", new GoalsPanel(ctx));
        addTab("Recurring", new RecurringPanel(ctx));
        addTab("Reports", new ReportsPanel(ctx));
        addTab("Settings", new SettingsPanel(ctx, this::updateWho));
        tabs.addChangeListener(e -> {
            int i = tabs.getSelectedIndex();
            if (i >= 0) {
                panels.get(i).refresh();
            }
        });

        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(6, 16, 0, 16));
        top.add(who, BorderLayout.WEST);
        JButton logout = Ui.button("Log out", () -> {
            close();
            onLogout.run();
        });
        top.add(logout, BorderLayout.EAST);
        setLayout(new BorderLayout());
        add(top, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        updateWho();
        setMinimumSize(new Dimension(980, 640));
        setSize(1100, 720);
        setLocationRelativeTo(null);

        // any keyboard or mouse activity resets the idle clock
        activity = event -> ctx.session().touch();
        Toolkit.getDefaultToolkit().addAWTEventListener(activity,
                AWTEvent.KEY_EVENT_MASK | AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);
        idleTimer = new Timer(30_000, e -> checkIdle());
        idleTimer.start();
    }

    private void addTab(String title, TabPanel panel) {
        panels.add(panel);
        tabs.addTab(title, panel);
    }

    private void updateWho() {
        who.setText("Signed in as " + ctx.session().user().fullName() + " (" + ctx.session().user().email() + ")");
    }

    /** Loads the first tab. Call after the window is visible. */
    public void start() {
        panels.get(0).refresh();
    }

    private void checkIdle() {
        if (!closing && ctx.session().idleTime().compareTo(IDLE_LIMIT) > 0) {
            close();
            onLogout.run();
            Ui.info(null, "Signed out", "You were signed out after " + IDLE_LIMIT.toMinutes()
                    + " minutes of inactivity. Please log in again.");
        }
    }

    private void close() {
        closing = true;
        idleTimer.stop();
        Toolkit.getDefaultToolkit().removeAWTEventListener(activity);
        ctx.session().logout();
        dispose();
    }
}
