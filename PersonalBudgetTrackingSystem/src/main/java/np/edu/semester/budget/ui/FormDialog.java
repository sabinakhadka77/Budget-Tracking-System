package np.edu.semester.budget.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.util.function.Supplier;

/**
 * A modal form. Subclasses add rows in their constructor, then implement {@link #prepare()}:
 * it reads and validates the fields on the EDT and returns the database work, which this class runs in
 * the background. A validation or database error keeps the dialog open so nothing typed is lost.
 */
abstract class FormDialog<R> extends JDialog {

    private final JPanel form = new JPanel(new GridBagLayout());
    private final JButton ok = new JButton();
    private final JButton cancel = new JButton("Cancel");
    private int row;

    protected FormDialog(Component parent, String title, String okText) {
        super(SwingUtilities.getWindowAncestor(parent), title, ModalityType.APPLICATION_MODAL);
        ok.setText(okText);
        form.setBorder(BorderFactory.createEmptyBorder(14, 14, 6, 14));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        buttons.add(cancel);
        buttons.add(ok);
        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(ok);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        cancel.addActionListener(e -> dispose());
        ok.addActionListener(e -> submit());
    }

    protected final void row(String label, JComponent field) {
        GridBagConstraints l = new GridBagConstraints();
        l.gridx = 0;
        l.gridy = row;
        l.anchor = GridBagConstraints.WEST;
        l.insets = new Insets(4, 0, 4, 12);
        form.add(new JLabel(label), l);
        GridBagConstraints f = new GridBagConstraints();
        f.gridx = 1;
        f.gridy = row;
        f.weightx = 1;
        f.fill = GridBagConstraints.HORIZONTAL;
        f.insets = new Insets(4, 0, 4, 0);
        form.add(field, f);
        row++;
    }

    protected final void note(String text) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row++;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(2, 0, 6, 0);
        form.add(Ui.muted("<html><body style='width:300px'>" + text + "</body></html>"), c);
    }

    /** Reads the fields (throw a ValidationException if invalid) and returns the work to run in the background. */
    protected abstract Supplier<R> prepare();

    protected void succeeded(R result) {
    }

    public final void open() {
        pack();
        setMinimumSize(new java.awt.Dimension(380, getHeight()));
        setLocationRelativeTo(getOwner());
        setVisible(true);
    }

    private void submit() {
        Supplier<R> work;
        try {
            work = prepare();
        } catch (RuntimeException e) {
            Ui.error(this, e);
            return;
        }
        ok.setEnabled(false);
        Ui.background(this, work, result -> {
            dispose();
            succeeded(result);
        }, () -> ok.setEnabled(true));
    }
}
