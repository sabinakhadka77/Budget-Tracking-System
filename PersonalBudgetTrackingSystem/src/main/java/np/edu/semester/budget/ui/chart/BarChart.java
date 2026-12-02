package np.edu.semester.budget.ui.chart;

import np.edu.semester.budget.model.MonthlyTotal;
import np.edu.semester.budget.util.MoneyUtil;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.math.BigDecimal;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

/** Income-versus-expense bars per month, with labelled axis and a text legend. */
public final class BarChart extends JComponent {

    private static final Color INCOME = new Color(0x2F9E6E);
    private static final Color EXPENSE = new Color(0xC2412D);

    private List<MonthlyTotal> data = List.of();

    public BarChart() {
        setPreferredSize(new Dimension(360, 220));
    }

    public void setData(List<MonthlyTotal> months) {
        this.data = months;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        FontMetrics fm = g2.getFontMetrics();
        Color text = getForeground() == null ? Color.DARK_GRAY : getForeground();

        BigDecimal max = BigDecimal.ZERO;
        for (MonthlyTotal m : data) {
            max = max.max(m.income()).max(m.expense());
        }
        if (max.signum() <= 0) {
            String msg = "No data for this period";
            g2.setColor(Color.GRAY);
            g2.drawString(msg, (getWidth() - fm.stringWidth(msg)) / 2, getHeight() / 2);
            g2.dispose();
            return;
        }
        double top = niceCeiling(max.doubleValue());

        // legend
        int lx = 8;
        g2.setColor(INCOME);
        g2.fillRect(lx, 6, 10, 10);
        g2.setColor(text);
        g2.drawString("Income", lx + 14, 6 + fm.getAscent() - 1);
        int ex = lx + 14 + fm.stringWidth("Income") + 18;
        g2.setColor(EXPENSE);
        g2.fillRect(ex, 6, 10, 10);
        g2.setColor(text);
        g2.drawString("Expense", ex + 14, 6 + fm.getAscent() - 1);

        int left = fm.stringWidth(compact(top)) + 14;
        int right = 8;
        int topY = 28;
        int bottomY = getHeight() - fm.getHeight() - 8;
        int plotW = getWidth() - left - right;
        int plotH = bottomY - topY;
        if (plotW < 20 || plotH < 20) {
            g2.dispose();
            return;
        }
        for (int i = 0; i <= 4; i++) {
            int y = bottomY - plotH * i / 4;
            g2.setColor(new Color(0xE3E5E8));
            g2.drawLine(left, y, left + plotW, y);
            g2.setColor(text);
            String label = compact(top * i / 4);
            g2.drawString(label, left - 6 - fm.stringWidth(label), y + fm.getAscent() / 2 - 1);
        }
        int slot = plotW / data.size();
        int barW = Math.max(4, Math.min(28, (slot - 10) / 2));
        for (int i = 0; i < data.size(); i++) {
            MonthlyTotal m = data.get(i);
            int cx = left + slot * i + slot / 2;
            bar(g2, cx - barW - 1, bottomY, plotH, barW, m.income().doubleValue() / top, INCOME);
            bar(g2, cx + 1, bottomY, plotH, barW, m.expense().doubleValue() / top, EXPENSE);
            String label = m.month().getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
            g2.setColor(text);
            g2.drawString(label, cx - fm.stringWidth(label) / 2, bottomY + fm.getAscent() + 3);
        }
        g2.dispose();
    }

    private static void bar(Graphics2D g2, int x, int bottom, int plotH, int w, double fraction, Color c) {
        int h = (int) Math.round(plotH * fraction);
        if (h <= 0) {
            return;
        }
        g2.setColor(c);
        g2.fillRect(x, bottom - h, w, h);
    }

    /** Rounds up to 1, 2, 2.5, 5 or 10 times a power of ten so the gridlines are tidy numbers. */
    static double niceCeiling(double value) {
        double pow = Math.pow(10, Math.floor(Math.log10(value)));
        double n = value / pow;
        double nice = n <= 1 ? 1 : n <= 2 ? 2 : n <= 2.5 ? 2.5 : n <= 5 ? 5 : 10;
        return nice * pow;
    }

    static String compact(double v) {
        if (v >= 1_000_000) {
            return trim(v / 1_000_000) + "M";
        }
        if (v >= 1_000) {
            return trim(v / 1_000) + "k";
        }
        return trim(v);
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : MoneyUtil.scale(BigDecimal.valueOf(v)).stripTrailingZeros().toPlainString();
    }
}
