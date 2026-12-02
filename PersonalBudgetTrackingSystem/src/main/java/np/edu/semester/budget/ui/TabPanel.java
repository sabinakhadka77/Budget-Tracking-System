package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import java.awt.BorderLayout;

/** One tab of the main window. It reloads its data from the services whenever it is shown. */
abstract class TabPanel extends JPanel {

    protected final AppContext ctx;

    protected TabPanel(AppContext ctx) {
        super(new BorderLayout(0, 10));
        this.ctx = ctx;
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
    }

    protected final int uid() {
        return ctx.session().userId();
    }

    /** Loads fresh data (in the background) and redraws. */
    abstract void refresh();
}
