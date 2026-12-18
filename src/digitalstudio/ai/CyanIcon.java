package digitalstudio.ai;

import com.intellij.ui.JBColor;
import javax.swing.Icon;
import java.awt.*;

enum CyanIcon implements Icon {
    SEND, STOP, DIFF, HISTORY, SETTINGS;

    private static final Color CYAN = new Color(0x1CC5F0);
    private static final Color INK = new JBColor(0x1F1F1F, 0xECECEC);

    public int getIconWidth() { return 16; }
    public int getIconHeight() { return 16; }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(INK);
            switch (this) {
                case SEND:
                    g.setColor(CYAN);
                    g.fillPolygon(new int[]{3, 14, 3}, new int[]{1, 8, 15}, 3);
                    break;
                case STOP:
                    g.fillRoundRect(2, 2, 12, 12, 3, 3);
                    break;
                case DIFF:
                    g.drawPolyline(new int[]{5, 2, 5}, new int[]{2, 5, 8}, 3);
                    g.drawLine(2, 5, 13, 5);
                    g.setColor(CYAN);
                    g.drawLine(3, 11, 14, 11);
                    g.drawPolyline(new int[]{11, 14, 11}, new int[]{8, 11, 14}, 3);
                    break;
                case HISTORY:
                    g.drawArc(2, 2, 12, 12, 160, -295);
                    g.drawPolyline(new int[]{1, 2, 5}, new int[]{3, 6, 5}, 3);
                    g.drawPolyline(new int[]{8, 8, 11}, new int[]{5, 8, 10}, 3);
                    break;
                case SETTINGS:
                    g.drawOval(3, 3, 10, 10);
                    for (int tooth = 0; tooth < 8; tooth++) {
                        g.drawLine(8, 1, 8, 3);
                        g.rotate(Math.PI / 4, 8, 8);
                    }
                    g.setColor(CYAN);
                    g.fillOval(6, 6, 4, 4);
                    break;
            }
        } finally {
            g.dispose();
        }
    }
}
