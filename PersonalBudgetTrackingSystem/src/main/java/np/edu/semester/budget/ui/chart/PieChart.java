package np.edu.semester.budget.ui.chart;

import np.edu.semester.budget.model.CategoryTotal;
import np.edu.semester.budget.util.MoneyUtil;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Pie chart with a legend that always shows name, amount and share, so meaning never depends on colour alone.
 * Shows the top 7 categories and groups the rest as "Other".
 */
public final class PieChart extends JComponent {

    static final Color[] PALETTE = {
            new Color(0x2E6FBA), new Color(0xE07B00), new Color(0x2F9E6E), new Color(0x8E5BB5),
            new Color(0xC2412D), new Color(0x0F8B8D), new Color(0xB59A1B), new Color(0x7A7F87)};

    private List<CategoryTotal> slices = List.of();
    private String emptyText = "No data for this period";

    public PieChart() {
        setPreferredSize(new Dimension(360, 220));
    }

    public void setData(List<CategoryTotal> data) {
        List<CategoryTotal> shown = new ArrayList<>();
        BigDecimal rest = BigDecimal.ZERO;
        for (int i = 0; i < data.size(); i++) {
            if (i < 7) {
                shown.add(data.get(i));
            } else {
                rest = rest.add(data.get(i).total());
            }
        }
        if (rest.signum() > 0) {
            shown.add(new CategoryTotal(-1, "Other (grouped)", MoneyUtil.scale(rest)));
        }
        this.slices = shown;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        FontMetrics fm = g2.getFontMetrics();
        BigDecimal total = BigDecimal.ZERO;
        for (CategoryTotal s : slices) {
            total = total.add(s.total());
        }
        if (total.signum() <= 0) {
            g2.setColor(Color.GRAY);
            g2.drawString(emptyText, (getWidth() - fm.stringWidth(emptyText)) / 2, getHeight() / 2);
            g2.dispose();
            return;
        }
        int size = Math.min(getHeight() - 16, (int) (getWidth() * 0.45));
        size = Math.max(size, 40);
        int x = 8;
        int y = (getHeight() - size) / 2;
        double start = 90;
        for (int i = 0; i < slices.size(); i++) {
            double extent = -360.0 * slices.get(i).total().doubleValue() / total.doubleValue();
            g2.setColor(PALETTE[i % PALETTE.length]);
            g2.fill(new Arc2D.Double(x, y, size, size, start, extent, Arc2D.PIE));
            start += extent;
        }
        g2.setColor(getParent() == null ? Color.WHITE : getParent().getBackground());
        g2.setStroke(new java.awt.BasicStroke(2f));
        start = 90;
        for (CategoryTotal s : slices) {
            double extent = -360.0 * s.total().doubleValue() / total.doubleValue();
            g2.draw(new Arc2D.Double(x, y, size, size, start, extent, Arc2D.PIE));
            start += extent;
        }

        int lx = x + size + 16;
        int rowHeight = fm.getHeight() + 6;
        int ly = Math.max(10, (getHeight() - rowHeight * slices.size()) / 2);
        for (int i = 0; i < slices.size(); i++) {
            CategoryTotal s = slices.get(i);
            int cy = ly + i * rowHeight;
            g2.setColor(PALETTE[i % PALETTE.length]);
            g2.fillRect(lx, cy + 2, 10, 10);
            g2.setColor(getForeground() == null ? Color.DARK_GRAY : getForeground());
            String pct = MoneyUtil.percent(s.total(), total).toPlainString() + "%";
            String text = s.name() + "  " + MoneyUtil.format(s.total()) + "  (" + pct + ")";
            int max = getWidth() - lx - 14;
            while (text.length() > 8 && fm.stringWidth(text) > max) {
                text = text.substring(0, text.length() - 2);
            }
            g2.drawString(text, lx + 16, cy + fm.getAscent());
        }
        g2.dispose();
    }
}
