/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import javax.swing.Icon;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.List;

/** Das Plaintext-Signet (blauer Kreis, weisser Pfeil, wie public/projectmind-icon.svg der Website), als Vektor gezeichnet. */
record Signet(int groesse) implements Icon {

    static final Color BLAU = new Color(0x2D2BFE);

    /** Pfeil aus dem SVG (viewBox 100 × 100); die abgerundeten Ecken sind dort Bögen mit Radius 4–6. */
    private static Path2D pfeil() {
        Path2D p = new Path2D.Double();
        p.moveTo(50, 18);
        p.lineTo(78, 46);
        p.quadTo(82, 52, 73.8, 56.2);
        p.lineTo(62, 56.2);
        p.lineTo(62, 76);
        p.quadTo(62, 80, 58, 80);
        p.lineTo(42, 80);
        p.quadTo(38, 80, 38, 76);
        p.lineTo(38, 56.2);
        p.lineTo(26.2, 56.2);
        p.quadTo(18, 52, 22, 46);
        p.closePath();
        return p;
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.translate(x, y);
        g2.scale(groesse / 100.0, groesse / 100.0);
        g2.setColor(BLAU);
        g2.fill(new Ellipse2D.Double(0, 0, 100, 100));
        g2.setColor(Color.WHITE);
        g2.fill(pfeil());
        g2.dispose();
    }

    @Override
    public int getIconWidth() {
        return groesse;
    }

    @Override
    public int getIconHeight() {
        return groesse;
    }

    Image bild() {
        BufferedImage b = new BufferedImage(groesse, groesse, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = b.createGraphics();
        paintIcon(null, g, 0, 0);
        g.dispose();
        return b;
    }

    /** Fenstersymbol in den üblichen Grössen (Titelleiste, Taskleiste, Alt-Tab). */
    static List<Image> fensterSymbole() {
        return List.of(16, 32, 48, 64, 128, 256).stream().map(n -> new Signet(n).bild()).toList();
    }
}
