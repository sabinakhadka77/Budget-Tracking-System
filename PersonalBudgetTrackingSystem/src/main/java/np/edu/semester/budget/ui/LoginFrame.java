package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.exception.ValidationException;
import np.edu.semester.budget.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Arrays;

/** Log in or register. Passwords are held as char[] and cleared as soon as they have been used. */
public final class LoginFrame extends JFrame {

    private final AppContext ctx;
    private final Runnable onLoggedIn;

    private final JTextField loginEmail = new JTextField(22);
    private final JPasswordField loginPassword = new JPasswordField(22);
    private final JButton loginButton = new JButton("Log in");

    private final JTextField regName = new JTextField(22);
    private final JTextField regEmail = new JTextField(22);
    private final JPasswordField regPassword = new JPasswordField(22);
    private final JPasswordField regConfirm = new JPasswordField(22);
    private final JButton registerButton = new JButton("Create account");

    public LoginFrame(AppContext ctx, Runnable onLoggedIn) {
        super("Personal Budget Tracker – Sign in");
        this.ctx = ctx;
        this.onLoggedIn = onLoggedIn;
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JLabel heading = Ui.title("Personal Budget Tracker");
        heading.setBorder(BorderFactory.createEmptyBorder(16, 20, 0, 20));

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Log in", loginTab());
        tabs.addTab("Register", registerTab());
        tabs.setBorder(BorderFactory.createEmptyBorder(8, 12, 12, 12));

        setLayout(new BorderLayout());
        add(heading, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
        getRootPane().setDefaultButton(loginButton);
        tabs.addChangeListener(e -> getRootPane().setDefaultButton(
                tabs.getSelectedIndex() == 0 ? loginButton : registerButton));
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
    }

    private JPanel loginTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        add(p, 0, "Email", loginEmail);
        add(p, 1, "Password", loginPassword);
        button(p, 2, loginButton);
        loginButton.addActionListener(e -> login());
        return p;
    }

    private JPanel registerTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        add(p, 0, "Full name", regName);
        add(p, 1, "Email", regEmail);
        add(p, 2, "Password", regPassword);
        add(p, 3, "Repeat password", regConfirm);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 1;
        c.gridy = 4;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 4, 0);
        p.add(Ui.muted("<html><body style='width:240px'>" + np.edu.semester.budget.util.Validator.PASSWORD_RULE + "</body></html>"), c);
        button(p, 5, registerButton);
        registerButton.addActionListener(e -> register());
        return p;
    }

    private static void add(JPanel p, int row, String label, javax.swing.JComponent field) {
        GridBagConstraints l = new GridBagConstraints();
        l.gridx = 0;
        l.gridy = row;
        l.anchor = GridBagConstraints.WEST;
        l.insets = new Insets(5, 0, 5, 12);
        p.add(new JLabel(label), l);
        GridBagConstraints f = new GridBagConstraints();
        f.gridx = 1;
        f.gridy = row;
        f.fill = GridBagConstraints.HORIZONTAL;
        f.weightx = 1;
        f.insets = new Insets(5, 0, 5, 0);
        p.add(field, f);
    }

    private static void button(JPanel p, int row, JButton b) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 1;
        c.gridy = row;
        c.anchor = GridBagConstraints.EAST;
        c.insets = new Insets(10, 0, 0, 0);
        p.add(b, c);
    }

    private void login() {
        String email = loginEmail.getText();
        char[] password = loginPassword.getPassword();
        loginPassword.setText("");
        loginButton.setEnabled(false);
        Ui.background(this, () -> {
            try {
                User user = ctx.auth().login(email, password);
                ctx.session().login(user);
                try {
                    ctx.recurring().processDue(user.id());     // catch up on anything that fell due while away
                } catch (RuntimeException e) {
                    java.util.logging.Logger.getLogger(LoginFrame.class.getName())
                            .log(java.util.logging.Level.WARNING, "Recurring catch-up failed", e);
                }
                return user;
            } finally {
                Arrays.fill(password, '\0');
            }
        }, user -> {
            loginButton.setEnabled(true);
            dispose();
            onLoggedIn.run();
        }, () -> {
            loginButton.setEnabled(true);
            loginPassword.requestFocusInWindow();
        });
    }

    private void register() {
        char[] password = regPassword.getPassword();
        char[] confirm = regConfirm.getPassword();
        if (!Arrays.equals(password, confirm)) {
            Arrays.fill(password, '\0');
            Arrays.fill(confirm, '\0');
            Ui.error(this, new ValidationException("The two passwords do not match."));
            return;
        }
        Arrays.fill(confirm, '\0');
        String name = regName.getText();
        String email = regEmail.getText();
        registerButton.setEnabled(false);
        Ui.background(this, () -> {
            try {
                return ctx.auth().register(name, email, password);
            } finally {
                Arrays.fill(password, '\0');
            }
        }, user -> {
            registerButton.setEnabled(true);
            regPassword.setText("");
            regConfirm.setText("");
            loginEmail.setText(user.email());
            Ui.info(this, "Account created", "Your account is ready. Log in with your email and password.");
        }, () -> registerButton.setEnabled(true));
    }
}
