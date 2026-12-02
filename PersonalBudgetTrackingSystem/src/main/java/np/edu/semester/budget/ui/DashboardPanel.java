package np.edu.semester.budget.ui;

import np.edu.semester.budget.AppContext;
import np.edu.semester.budget.model.BudgetUsage;
import np.edu.semester.budget.model.DashboardData;
import np.edu.semester.budget.model.Transaction;
import np.edu.semester.budget.model.TransactionType;
import np.edu.semester.budget.ui.chart.BarChart;
import np.edu.semester.budget.ui.chart.MeterBar;
import np.edu.semester.budget.ui.chart.PieChart;
import np.edu.semester.budget.util.MoneyUtil;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.util.List;

final class DashboardPanel extends TabPanel {

    private final JLabel heading = Ui.title("Dashboard");
    private final JLabel balance = value();
    private final JLabel income = value();
    private final JLabel expense = value();
    private final JLabel net = value();
    private final JPanel budgetBox = new JPanel();
    private final RowTable<Transaction> recent = new RowTable<>(List.of(
            RowTable.Column.left("Date", t -> t.date().toString()),
            RowTable.Column.left("Category", Transaction::categoryName),
            RowTable.Column.right("Amount", t -> (t.type() == TransactionType.EXPENSE ? "− " : "+ ")
                    + MoneyUtil.format(t.amount()))));
    private final PieChart pie = new PieChart();
    private final BarChart bars = new BarChart();

    DashboardPanel(AppContext ctx) {
        super(ctx);
        add(heading, BorderLayout.NORTH);

        JPanel cards = new JPanel(new GridLayout(1, 4, 12, 0));
        cards.add(card("Total balance (all time)", balance));
        cards.add(card("Income this month", income));
        cards.add(card("Expenses this month", expense));
        cards.add(card("Net this month", net));

        budgetBox.setLayout(new BoxLayout(budgetBox, BoxLayout.Y_AXIS));
        JPanel budgetWrap = new JPanel(new BorderLayout());
        budgetWrap.add(budgetBox, BorderLayout.NORTH);

        recent.setForegroundRule((t, col) -> col == 2 ? (t.type() == TransactionType.EXPENSE ? Ui.BAD : Ui.GOOD) : null);
        recent.setColumnWidths(90, 140, 130);

        JPanel grid = new JPanel(new GridLayout(2, 2, 12, 12));
        grid.add(titled("Budgets this month", new JScrollPane(budgetWrap)));
        grid.add(titled("Where the money went this month", pie));
        grid.add(titled("Recent transactions", new JScrollPane(recent)));
        grid.add(titled("Last 6 months", bars));

        JPanel center = new JPanel(new BorderLayout(0, 12));
        center.add(cards, BorderLayout.NORTH);
        center.add(grid, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);
    }

    @Override
    void refresh() {
        int u = uid();
        Ui.background(this, () -> ctx.reports().dashboard(u), this::show);
    }

    private void show(DashboardData d) {
        heading.setText("Dashboard – " + d.month().getMonth().getDisplayName(java.time.format.TextStyle.FULL,
                java.util.Locale.ENGLISH) + " " + d.month().getYear());
        set(balance, d.allTime().balance());
        income.setText(MoneyUtil.format(d.thisMonth().income()));
        income.setForeground(Ui.GOOD);
        expense.setText(MoneyUtil.format(d.thisMonth().expense()));
        expense.setForeground(Ui.BAD);
        set(net, d.thisMonth().balance());

        budgetBox.removeAll();
        if (d.budgets().isEmpty()) {
            budgetBox.add(Ui.muted("No budget set for this month. Add one on the Budgets tab."));
        }
        for (BudgetUsage u : d.budgets()) {
            JPanel row = new JPanel(new BorderLayout(0, 2));
            row.setBorder(BorderFactory.createEmptyBorder(4, 4, 6, 4));
            Color c = Ui.statusColor(u.status());
            JLabel text = new JLabel("<html><b>" + escape(u.label()) + "</b> – " + MoneyUtil.format(u.spent())
                    + " of " + MoneyUtil.format(u.budget().limit()) + " (" + u.percent() + "%) · "
                    + "<font color='" + hex(c) + "'>" + u.status() + "</font></html>");
            row.add(text, BorderLayout.NORTH);
            row.add(new MeterBar().set(u.percent(), c), BorderLayout.CENTER);
            row.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, 46));
            budgetBox.add(row);
        }
        budgetBox.revalidate();
        budgetBox.repaint();

        recent.setRows(d.recent());
        pie.setData(d.expenseBreakdown());
        bars.setData(d.trend());
    }

    private static void set(JLabel label, BigDecimal amount) {
        label.setText(MoneyUtil.format(amount));
        label.setForeground(amount.signum() < 0 ? Ui.BAD : Ui.GOOD);
    }

    private static JLabel value() {
        JLabel l = new JLabel("–");
        l.setFont(l.getFont().deriveFont(Font.BOLD, 20f));
        return l;
    }

    private static JPanel card(String title, JLabel value) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0xC8CBD0)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        p.add(Ui.muted(title), BorderLayout.NORTH);
        p.add(value, BorderLayout.CENTER);
        return p;
    }

    static JPanel titled(String title, java.awt.Component content) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createTitledBorder(title));
        p.add(content, BorderLayout.CENTER);
        return p;
    }

    static String hex(Color c) {
        return String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
    }

    static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
