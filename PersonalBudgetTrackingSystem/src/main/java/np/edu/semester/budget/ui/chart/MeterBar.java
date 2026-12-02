package np.edu.semester.budget.ui.chart;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.math.BigDecimal;

/** A horizontal progress bar drawn by hand, so its colour is the same on every look and feel. */
public final class MeterBar extends JComponent {

    private double fraction;
    private Color color = new Color(0x1B7F4B);

    public MeterBar() {
        setPreferredSize(new Dimension(120, 14));
        setOpaque(false);
    }

    /** @param percent 0..100+ (anything above 100 fills the bar) */
    public MeterBar set(BigDecimal percent, Color fill) {
        this.fraction = Math.max(0, Math.min(1, percent.doubleValue() / 100.0));
        this.color = fill;
        repaint();
        return this;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int h = Math.min(12, getHeight() - 2);
        int y = (getHeight() - h) / 2;
        int w = getWidth() - 2;
        g2.setColor(new Color(0xDADCE0));
        g2.fillRoundRect(1, y, w, h, h, h);
        int filled = (int) Math.round(w * fraction);
        if (filled > 0) {
            g2.setColor(color);
            g2.fillRoundRect(1, y, Math.max(filled, h), h, h, h);
        }
        g2.dispose();
    }
}
