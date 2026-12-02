package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.model.AuditEntry;
import np.edu.semester.budget.model.User;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

/** Profile, password change and the user's own activity log. */
final class SettingsPanel extends TabPanel {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final JTextField name = new JTextField(22);
    private final JTextField email = new JTextField(22);
    private final JPasswordField current = new JPasswordField(22);
    private final JPasswordField next = new JPasswordField(22);
    private final JPasswordField confirm = new JPasswordField(22);
    private final RowTable<AuditEntry> log = new RowTable<>(List.of(
            RowTable.Column.left("When", e -> e.createdAt() == null ? "" : e.createdAt().format(STAMP)),
            RowTable.Column.left("Action", AuditEntry::action),
            RowTable.Column.left("What", e -> e.entity() + (e.details() == null ? "" : " – " + e.details()))));
    private final Runnable onProfileChanged;

    SettingsPanel(AppContext ctx, Runnable onProfileChanged) {
        super(ctx);
        this.onProfileChanged = onProfileChanged;
        add(Ui.title("Settings"), BorderLayout.NORTH);

        JPanel profile = new JPanel(new GridBagLayout());
        profile.setBorder(BorderFactory.createTitledBorder("Profile"));
        addRow(profile, 0, "Full name", name);
        addRow(profile, 1, "Email", email);
        addButton(profile, 2, Ui.button("Save profile", this::saveProfile));

        JPanel password = new JPanel(new GridBagLayout());
        password.setBorder(BorderFactory.createTitledBorder("Change password"));
        addRow(password, 0, "Current password", current);
        addRow(password, 1, "New password", next);
        addRow(password, 2, "Repeat new password", confirm);
        GridBagConstraints hint = new GridBagConstraints();
        hint.gridx = 0;
        hint.gridy = 3;
        hint.gridwidth = 2;
        hint.anchor = GridBagConstraints.WEST;
        hint.insets = new Insets(0, 8, 4, 8);
        password.add(Ui.muted("<html><body style='width:300px'>" + np.edu.semester.budget.util.Validator.PASSWORD_RULE + "</body></html>"), hint);
        addButton(password, 4, Ui.button("Change password", this::changePassword));

        JPanel forms = new JPanel(new GridLayout(1, 2, 12, 0));
        forms.add(profile);
        forms.add(password);

        JPanel activity = new JPanel(new BorderLayout());
        activity.setBorder(BorderFactory.createTitledBorder("Recent activity (your account only)"));
        log.setColumnWidths(130, 90, 420);
        activity.add(new JScrollPane(log), BorderLayout.CENTER);

        JPanel center = new JPanel(new BorderLayout(0, 12));
        center.add(forms, BorderLayout.NORTH);
        center.add(activity, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);
    }

    private static void addRow(JPanel p, int row, String label, JTextField field) {
        GridBagConstraints l = new GridBagConstraints();
        l.gridx = 0;
        l.gridy = row;
        l.anchor = GridBagConstraints.WEST;
        l.insets = new Insets(4, 8, 4, 8);
        p.add(new JLabel(label), l);
        GridBagConstraints f = new GridBagConstraints();
        f.gridx = 1;
        f.gridy = row;
        f.weightx = 1;
        f.fill = GridBagConstraints.HORIZONTAL;
        f.insets = new Insets(4, 0, 4, 8);
        p.add(field, f);
    }

    private static void addButton(JPanel p, int row, javax.swing.JButton b) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 1;
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(6, 0, 8, 8);
        p.add(b, c);
    }

    @Override
    void refresh() {
        int u = uid();
        Ui.background(this, () -> new Object[]{ctx.audit().recent(u, 50)}, result -> {
            @SuppressWarnings("unchecked")
            List<AuditEntry> entries = (List<AuditEntry>) result[0];
            log.setRows(entries);
        });
        User user = ctx.session().user();
        name.setText(user.fullName());
        email.setText(user.email());
    }

    private void saveProfile() {
        String n = name.getText();
        String e = email.getText();
        int u = uid();
        Ui.background(this, () -> ctx.auth().updateProfile(u, n, e), updated -> {
            ctx.session().refreshUser(updated);
            onProfileChanged.run();
            Ui.info(this, "Profile", "Your profile was updated.");
            refresh();
        });
    }

    private void changePassword() {
        char[] cur = current.getPassword();
        char[] nw = next.getPassword();
        char[] again = confirm.getPassword();
        if (!Arrays.equals(nw, again)) {
            wipe(cur, nw, again);
            Ui.error(this, new np.edu.semester.budget.exception.ValidationException("The two new passwords do not match."));
            return;
        }
        int u = uid();
        Ui.background(this, () -> {
            try {
                ctx.auth().changePassword(u, cur, nw);
            } finally {
                wipe(cur, nw, again);
            }
            return null;
        }, ignored -> {
            current.setText("");
            next.setText("");
            confirm.setText("");
            Ui.info(this, "Password", "Your password was changed.");
            refresh();
        }, () -> {
        });
    }

    private static void wipe(char[]... arrays) {
        for (char[] a : arrays) {
            Arrays.fill(a, '\0');
        }
    }
}
