/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.fonts.inter.FlatInterFont;
import com.formdev.flatlaf.ui.FlatLineBorder;
import net.codecrete.qrbill.generator.Address;
import net.codecrete.qrbill.generator.Bill;
import net.codecrete.qrbill.generator.Language;
import net.codecrete.qrbill.generator.Payments;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import java.awt.font.TextAttribute;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ein Fenster: Rechnung (PDF oder Scan) hineinziehen, alle Felder der QR-Rechnung prüfen und korrigieren,
 * PDF mit Zahlteil als letzter Seite erzeugen. Kein Netzzugriff, keine Telemetrie; die Rechnungen
 * enthalten Daten Dritter.
 */
public final class Start {

    private static final Color FEHLER = new Color(0xC0, 0x1C, 0x28);
    private static final Color ERFOLG = new Color(0x0B, 0x7A, 0x3E);
    /** Grautöne der Website (src/styles/global.css, «ink»). */
    private static final Color INK_50 = new Color(0xF7F7FA);
    private static final Color INK_100 = new Color(0xECECF3);
    private static final Color INK_200 = new Color(0xDCDDE8);
    private static final Color INK_300 = new Color(0xB6B7C4);
    private static final Color INK_500 = new Color(0x6B6C80);
    private static final Color INK_700 = new Color(0x2A2B3A);
    private static final Color INK_900 = new Color(0x0A0A14);
    static final String KONTAKT = "hello@plaintext.ch";

    final JFrame fenster = new JFrame("Plaintext QR-Rechnung");
    private final JLabel ablage = new JLabel(
            "<html><b style='font-size:1.15em'>Rechnung hierher ziehen</b><br>"
                    + "<span style='color:#6b6c80'>PDF oder Scan (JPG, PNG, TIFF) – oder klicken zum Auswählen</span></html>",
            SwingConstants.CENTER);
    private final JLabel datei = new JLabel(" ");
    final JComboBox<String> betrag = new JComboBox<>();
    private final JComboBox<String> waehrung = new JComboBox<>(new String[]{"CHF", "EUR"});
    private final JLabel betragHerkunft = new JLabel(" ");
    private final JTextField iban = new JTextField(26);
    private final JTextField name = new JTextField(26);
    private final JTextField strasse = new JTextField(20);
    private final JTextField hausnummer = new JTextField(5);
    private final JTextField plz = new JTextField(6);
    private final JTextField ort = new JTextField(18);
    private final JTextField land = new JTextField("CH", 3);
    final JTextField zName = new JTextField(26);
    private final JTextField zStrasse = new JTextField(20);
    private final JTextField zHausnummer = new JTextField(5);
    private final JTextField zPlz = new JTextField(6);
    private final JTextField zOrt = new JTextField(18);
    private final JTextField zLand = new JTextField("CH", 3);
    private final JComboBox<String> referenzTyp = new JComboBox<>(new String[]{
            "automatisch", Bill.REFERENCE_TYPE_QR_REF, Bill.REFERENCE_TYPE_CRED_REF, Bill.REFERENCE_TYPE_NO_REF});
    private final JTextField referenz = new JTextField(26);
    final JTextField mitteilung = new JTextField(26);
    private final JTextField rechnungsInfo = new JTextField(26);
    private final JComboBox<Language> sprache = new JComboBox<>(new Language[]{Language.DE, Language.FR, Language.IT, Language.EN});
    final JButton erzeugen = new JButton("PDF mit Zahlteil erzeugen");
    final JLabel meldung = new JLabel(" ");
    private final JButton ordnerOeffnen = new JButton("Ordner öffnen");
    final JButton korrekturenEinfuellen = new JButton("Gemerkte Korrekturen einfüllen");
    private Korrekturen korrekturen = new Korrekturen();
    /** Schlüssel der geladenen Rechnung und die Werte der festen Felder direkt nach der Erkennung. */
    private String korrekturSchluessel;
    private Map<String, String> erkannt = Map.of();
    /** Feldschlüssel der Validierung (SwissQRBill) → Eingabefeld, damit Fehler am Feld stehen. */
    private final Map<String, JComponent> feldZu = Map.ofEntries(
            Map.entry("account", iban), Map.entry("amount", betrag), Map.entry("currency", waehrung),
            Map.entry("creditor.name", name), Map.entry("creditor.street", strasse),
            Map.entry("creditor.houseNo", hausnummer), Map.entry("creditor.postalCode", plz),
            Map.entry("creditor.town", ort), Map.entry("creditor.countryCode", land),
            Map.entry("debtor.name", zName), Map.entry("debtor.street", zStrasse),
            Map.entry("debtor.houseNo", zHausnummer), Map.entry("debtor.postalCode", zPlz),
            Map.entry("debtor.town", zOrt), Map.entry("debtor.countryCode", zLand),
            Map.entry("reference", referenz), Map.entry("referenceType", referenzTyp),
            Map.entry("unstructuredMessage", mitteilung), Map.entry("billInformation", rechnungsInfo));

    private Path original;
    private byte[] originalPdf;
    private String rechnungsNummer;
    Path ergebnis;

    public static void main(String[] args) {
        // PDFBox meldet sonst "SCHWERWIEGEND: Unmapping is not supported" (harmlos, Java-Modulsperre)
        System.setProperty("org.apache.commons.logging.Log", "org.apache.commons.logging.impl.NoOpLog");
        if (args.length > 0 && args[0].equals("--selbsttest")) {
            System.exit(Selbsttest.ausfuehren());
        }
        try {
            Datenordner.uebernehmen(Datenordner.ORDNER, Datenordner.ALT);
        } catch (IOException e) {
            System.err.println("Alte Daten nicht nach " + Datenordner.ORDNER + " übernommen: " + e); // alter Ordner bleibt unberührt
        }
        System.setProperty("apple.laf.useScreenMenuBar", "true"); // macOS: Menü oben in der Systemleiste
        System.setProperty("apple.awt.application.name", "Plaintext QR-Rechnung");
        SwingUtilities.invokeLater(() -> {
            aussehen();
            Start s = new Start();
            s.zeigen();
            if (args.length > 0) {
                s.laden(Path.of(args[0])); // Datei aufs Programmsymbol gezogen
            }
        });
    }

    /** Plaintext-Brand: FlatLaf hell, Akzent im Blau des Signets, Schrift Inter (wie plaintext.ch), runde Ecken. */
    static void aussehen() {
        FlatInterFont.install();
        FlatLightLaf.setPreferredFontFamily(FlatInterFont.FAMILY);
        FlatLaf.registerCustomDefaultsSource("ch.plaintext.qrzahlteil"); // FlatLightLaf.properties
        FlatLightLaf.setup();
    }

    void zeigen() {
        empfaengerAnzeigen();

        ablage.setPreferredSize(new Dimension(0, 104));
        ablage.setOpaque(true);
        ablage.setBackground(Color.WHITE);
        ablageRand(INK_300);
        ablage.setIcon(new Signet(30));
        ablage.setIconTextGap(14);
        ablage.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        ablage.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent ev) {
                waehlen();
            }

            @Override
            public void mouseEntered(MouseEvent ev) {
                ablageRand(Signet.BLAU);
            }

            @Override
            public void mouseExited(MouseEvent ev) {
                ablageRand(INK_300);
            }
        });
        TransferHandler ziehen = new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport t) {
                return t.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
            }

            @Override
            @SuppressWarnings("unchecked")
            public boolean importData(TransferSupport t) {
                try {
                    List<File> dateien = (List<File>) t.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    if (!dateien.isEmpty()) {
                        laden(dateien.getFirst().toPath());
                        return true;
                    }
                } catch (Exception ex) {
                    fehler("Die Datei liess sich nicht übernehmen: " + ex.getMessage());
                }
                return false;
            }
        };
        ablage.setTransferHandler(ziehen);

        betrag.setEditable(true);
        betrag.setPrototypeDisplayValue("999'999.99   (Total Rechnung …)");
        betragHerkunft.setFont(betragHerkunft.getFont().deriveFont(Font.ITALIC, betragHerkunft.getFont().getSize2D() - 1));
        betragHerkunft.setForeground(INK_500);

        JPanel zahlung = karte("Zahlung");
        int y = 0;
        y = zeile(zahlung, y, "Betrag / Währung", paar(betrag, waehrung));
        zeile(zahlung, y, "", betragHerkunft);
        JPanel referenzKarte = karte("Referenz und Mitteilung");
        y = 0;
        y = zeile(referenzKarte, y, "Referenzart", referenzTyp);
        y = zeile(referenzKarte, y, "Referenz", referenz);
        y = zeile(referenzKarte, y, "Mitteilung", mitteilung);
        y = zeile(referenzKarte, y, "Rechnungsinfo", rechnungsInfo);
        zeile(referenzKarte, y, "Sprache Zahlteil", sprache);
        referenz.putClientProperty("JTextField.placeholderText", "leer = automatisch");
        JPanel empfaenger = karte("Zahlungsempfänger · wird gemerkt");
        y = 0;
        y = zeile(empfaenger, y, "Konto", iban);
        y = zeile(empfaenger, y, "Name", name);
        y = zeile(empfaenger, y, "Strasse / Nr.", paar(strasse, hausnummer));
        y = zeile(empfaenger, y, "PLZ / Ort", paar(plz, ort));
        zeile(empfaenger, y, "Land", land);
        iban.putClientProperty("JTextField.placeholderText", "IBAN oder QR-IBAN");
        JPanel zahler = karte("Zahlungspflichtiger");
        y = 0;
        y = zeile(zahler, y, "Name", zName);
        y = zeile(zahler, y, "Strasse / Nr.", paar(zStrasse, zHausnummer));
        y = zeile(zahler, y, "PLZ / Ort", paar(zPlz, zOrt));
        zeile(zahler, y, "Land", zLand);
        zName.putClientProperty("JTextField.placeholderText", "leer = von Hand auszufüllen");

        JPanel raster = new JPanel(new GridLayout(2, 2, 16, 16));
        raster.setOpaque(false);
        raster.add(zahlung);
        raster.add(referenzKarte);
        raster.add(empfaenger);
        raster.add(zahler);

        JPanel koerper = new JPanel(new BorderLayout(0, 16));
        koerper.setBackground(INK_50);
        koerper.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        JPanel oben = new JPanel(new BorderLayout(0, 6));
        oben.setOpaque(false);
        oben.add(ablage, BorderLayout.CENTER);
        datei.setForeground(INK_500);
        oben.add(datei, BorderLayout.SOUTH);
        koerper.add(oben, BorderLayout.NORTH);
        koerper.add(raster, BorderLayout.CENTER);
        JScrollPane rollen = new JScrollPane(koerper);
        rollen.setBorder(null);
        rollen.getVerticalScrollBar().setUnitIncrement(16);

        erzeugen.setEnabled(false);
        erzeugen.addActionListener(ev -> erzeugen());
        erzeugen.putClientProperty("JButton.buttonType", "default");
        korrekturenEinfuellen.setVisible(false);
        korrekturenEinfuellen.addActionListener(ev -> korrekturenAnwenden());
        korrekturenEinfuellen.setToolTipText("Für diese Rechnung (gleiche IBAN und gleicher Zahlungspflichtiger) "
                + "sind Korrekturen aus früheren Rechnungen gespeichert.");
        ordnerOeffnen.setVisible(false);
        ordnerOeffnen.addActionListener(ev -> {
            try {
                Desktop.getDesktop().open(ergebnis.getParent().toFile());
            } catch (Exception ex) {
                fehler("Der Ordner liess sich nicht öffnen: " + ergebnis.getParent());
            }
        });
        JPanel knoepfe = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        knoepfe.setOpaque(false);
        knoepfe.add(korrekturenEinfuellen);
        knoepfe.add(ordnerOeffnen);
        knoepfe.add(erzeugen);
        JPanel unten = new JPanel(new BorderLayout(16, 0));
        unten.setBackground(Color.WHITE);
        unten.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, INK_100),
                BorderFactory.createEmptyBorder(12, 24, 12, 24)));
        unten.add(meldung, BorderLayout.CENTER);
        unten.add(knoepfe, BorderLayout.EAST);

        JPanel inhalt = new JPanel(new BorderLayout());
        inhalt.add(kopf(), BorderLayout.NORTH);
        inhalt.add(rollen, BorderLayout.CENTER);
        inhalt.add(unten, BorderLayout.SOUTH);
        inhalt.setTransferHandler(ziehen);
        fenster.setContentPane(inhalt);
        fenster.setJMenuBar(menue());
        fenster.setIconImages(Signet.fensterSymbole());
        fenster.getRootPane().setDefaultButton(erzeugen);
        fenster.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        fenster.pack();
        fenster.setMinimumSize(new Dimension(760, 560));
        fenster.setLocationRelativeTo(null);
        fenster.setVisible(true);
    }

    private void empfaengerAnzeigen() {
        try {
            empfaengerSetzen(Empfaenger.laden());
        } catch (Exception ex) {
            fehler("Die gespeicherten Empfängerdaten liessen sich nicht lesen: " + ex.getMessage());
        }
        try {
            korrekturen = Korrekturen.laden();
        } catch (Exception ex) {
            fehler("Die gemerkten Korrekturen liessen sich nicht lesen: " + ex.getMessage());
        }
    }

    /** Werte der Felder, die als Korrektur gemerkt werden (Schlüssel wie {@link Korrekturen#FELDER}). */
    Map<String, String> festeFelder() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("zahler.name", zName.getText().strip());
        m.put("zahler.strasse", zStrasse.getText().strip());
        m.put("zahler.hausnummer", zHausnummer.getText().strip());
        m.put("zahler.plz", zPlz.getText().strip());
        m.put("zahler.ort", zOrt.getText().strip());
        m.put("zahler.land", zLand.getText().strip());
        m.put("waehrung", String.valueOf(waehrung.getSelectedItem()));
        m.put("referenzart", String.valueOf(referenzTyp.getSelectedItem()));
        m.put("rechnungsinfo", rechnungsInfo.getText().strip());
        m.put("sprache", String.valueOf(sprache.getSelectedItem()));
        return m;
    }

    private void korrekturenAnwenden() {
        Map<String, String> k = korrekturen.fuer(korrekturSchluessel);
        Map<String, JTextField> texte = Map.of("zahler.name", zName, "zahler.strasse", zStrasse,
                "zahler.hausnummer", zHausnummer, "zahler.plz", zPlz, "zahler.ort", zOrt, "zahler.land", zLand,
                "rechnungsinfo", rechnungsInfo);
        k.forEach((feld, wert) -> {
            if (texte.containsKey(feld)) {
                texte.get(feld).setText(wert);
            }
        });
        if (k.containsKey("waehrung")) {
            waehrung.setSelectedItem(k.get("waehrung"));
        }
        if (k.containsKey("referenzart")) {
            referenzTyp.setSelectedItem(k.get("referenzart"));
        }
        if (k.containsKey("sprache")) {
            for (Language l : Language.values()) {
                if (l.name().equals(k.get("sprache"))) {
                    sprache.setSelectedItem(l);
                }
            }
        }
        erfolg(k.size() + " gemerkte Korrektur(en) eingefüllt – bitte prüfen.");
    }

    private void korrekturKnopfAktualisieren() {
        korrekturenEinfuellen.setVisible(!korrekturen.fuer(korrekturSchluessel).isEmpty());
    }

    private void empfaengerSetzen(Empfaenger e) {
        iban.setText(e.iban());
        name.setText(e.name());
        strasse.setText(e.strasse());
        hausnummer.setText(e.hausnummer());
        plz.setText(e.plz());
        ort.setText(e.ort());
        land.setText(e.land());
    }

    private void ablageRand(Color farbe) {
        ablage.setBorder(BorderFactory.createDashedBorder(farbe, 2, 6, 4, true));
    }

    /** Kopfzeile wie die Navigation von plaintext.ch: Signet, Name, feine Linie. */
    private static JPanel kopf() {
        JLabel titel = new JLabel("Plaintext QR-Rechnung", new Signet(26), SwingConstants.LEFT);
        titel.setIconTextGap(10);
        titel.setFont(titel.getFont().deriveFont(Font.BOLD, titel.getFont().getSize2D() + 5));
        titel.setForeground(INK_900);
        JLabel von = new JLabel("plaintext");
        von.setFont(von.getFont().deriveFont(Font.BOLD));
        von.setForeground(INK_500);
        JPanel k = new JPanel(new BorderLayout());
        k.setBackground(Color.WHITE);
        k.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, INK_100),
                BorderFactory.createEmptyBorder(14, 24, 14, 24)));
        k.add(titel, BorderLayout.WEST);
        k.add(von, BorderLayout.EAST);
        return k;
    }

    private JMenuBar menue() {
        int strg = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        JMenu datei = new JMenu("Datei");
        JMenuItem oeffnen = new JMenuItem("Rechnung öffnen …");
        oeffnen.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_O, strg));
        oeffnen.addActionListener(ev -> waehlen());
        JMenuItem exportieren = new JMenuItem("Daten exportieren …");
        exportieren.addActionListener(ev -> exportieren());
        JMenuItem importieren = new JMenuItem("Daten importieren …");
        importieren.addActionListener(ev -> importieren());
        JMenuItem beenden = new JMenuItem("Beenden");
        beenden.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_Q, strg));
        beenden.addActionListener(ev -> fenster.dispatchEvent(new WindowEvent(fenster, WindowEvent.WINDOW_CLOSING)));
        datei.add(oeffnen);
        datei.addSeparator();
        datei.add(exportieren);
        datei.add(importieren);
        datei.addSeparator();
        datei.add(beenden);
        JMenu hilfe = new JMenu("Hilfe");
        JMenuItem ueber = new JMenuItem("Über Plaintext QR-Rechnung");
        ueber.addActionListener(ev -> ueber());
        hilfe.add(ueber);
        JMenuBar leiste = new JMenuBar();
        leiste.add(datei);
        leiste.add(hilfe);
        return leiste;
    }

    /** Schreibt die gespeicherten Eingaben (Zahlungsempfänger, gemerkte Korrekturen) in eine JSON-Datei, z.B. für einen zweiten Rechner. */
    private void exportieren() {
        Path ziel = dateiWaehlen("Daten exportieren", true, Path.of("plaintext-qr-rechnung-daten.json"), null);
        if (ziel == null) {
            return;
        }
        if (Files.exists(ziel) && JOptionPane.showConfirmDialog(fenster, ziel.getFileName() + " gibt es schon. Überschreiben?",
                "Daten exportieren", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            Files.writeString(ziel, new Daten(Empfaenger.laden(), korrekturen).alsJson());
            erfolg("Exportiert: " + ziel);
        } catch (Exception ex) {
            fehler("Der Export liess sich nicht schreiben: " + ex.getMessage());
        }
    }

    /** Liest einen Export, prüft ihn und ersetzt nach Rückfrage die gespeicherten Eingaben. */
    private void importieren() {
        Path quelle = dateiWaehlen("Daten importieren", false, null, "QR-Rechnung-Daten (JSON)", "json");
        if (quelle == null) {
            return;
        }
        try {
            Daten d = Daten.ausJson(Files.readString(quelle));
            Empfaenger neu = d.empfaenger();
            String text = "Die gespeicherten Daten werden ersetzt durch:\n\n" + neu.name() + "\n" + neu.strasse() + " "
                    + neu.hausnummer() + "\n" + neu.plz() + " " + neu.ort() + " (" + neu.land() + ")\n"
                    + Payments.formatIBAN(neu.iban()) + "\n\nund " + d.korrekturen().anzahl()
                    + " Rechnung(en) mit gemerkten Korrekturen.\n\nÜberschreiben?";
            if (JOptionPane.showConfirmDialog(fenster, text, "Daten importieren", JOptionPane.YES_NO_OPTION)
                    != JOptionPane.YES_OPTION) {
                return;
            }
            neu.speichern();
            d.korrekturen().speichern();
            empfaengerSetzen(neu);
            korrekturen = d.korrekturen();
            korrekturKnopfAktualisieren();
            erfolg("Importiert: " + quelle.getFileName());
        } catch (IllegalArgumentException ex) {
            fehler(ex.getMessage());
        } catch (Exception ex) {
            fehler("Der Import liess sich nicht lesen: " + ex.getMessage());
        }
    }

    private void ueber() {
        String version = Start.class.getPackage().getImplementationVersion();
        JOptionPane.showMessageDialog(fenster, """
                Plaintext QR-Rechnung %s
                © Plaintext GmbH · Mozilla Public License 2.0
                https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung

                Läuft komplett lokal: kein Netz, keine Telemetrie.
                Bereitstellung «as is», ohne Gewähr; gepflegt nach best effort.
                Rückmeldungen und Sicherheitsbefunde: %s""".formatted(version == null ? "(Entwicklung)" : version, KONTAKT),
                "Über Plaintext QR-Rechnung", JOptionPane.INFORMATION_MESSAGE, new Signet(56));
    }

    private static JPanel paar(JComponent a, JComponent b) {
        JPanel p = new JPanel(new BorderLayout(6, 0));
        p.setOpaque(false);
        p.add(a, BorderLayout.CENTER);
        p.add(b, BorderLayout.EAST);
        return p;
    }

    /** Weisse Karte mit Titel in der Art der Randbeschriftung von plaintext.ch (klein, gesperrt, grau). */
    private static JPanel karte(String titel) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(new FlatLineBorder(new Insets(0, 0, 0, 0), INK_200, 1, 12),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        JLabel k = new JLabel(titel.toUpperCase());
        k.setFont(k.getFont().deriveFont(Font.BOLD, k.getFont().getSize2D() - 2)
                .deriveFont(Map.of(TextAttribute.TRACKING, 0.08)));
        k.setForeground(INK_500);
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 8, 0);
        p.add(k, c);
        // Füller unten, damit die Zeilen oben bleiben, wenn die Nachbarkarte höher ist
        GridBagConstraints f = new GridBagConstraints();
        f.gridy = 99;
        f.weighty = 1;
        p.add(Box.createGlue(), f);
        return p;
    }

    private static int zeile(JPanel p, int y, String text, JComponent feld) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = y + 1;
        c.insets = new Insets(3, 0, 3, 10);
        c.anchor = GridBagConstraints.WEST;
        JLabel l = new JLabel(text);
        l.setForeground(INK_700);
        l.setLabelFor(feld);
        p.add(l, c);
        c.gridx = 1;
        c.insets = new Insets(3, 0, 3, 0);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        p.add(feld, c);
        return y + 1;
    }

    private void waehlen() {
        Path p = dateiWaehlen("Rechnung öffnen", false, null, "Rechnungen (PDF, JPG, PNG, TIFF)",
                "pdf", "jpg", "jpeg", "png", "tif", "tiff");
        if (p != null) {
            laden(p);
        }
    }

    /** In der App Sandbox (Mac App Store, Karte 2751) gibt nur der native Dialog Zugriff ausserhalb des Containers. */
    static final boolean SANDBOX = System.getenv("APP_SANDBOX_CONTAINER_ID") != null;

    /** Datei zum Öffnen oder Speichern wählen; {@code vorschlag} nur beim Speichern. Gibt null bei Abbruch zurück. */
    private Path dateiWaehlen(String titel, boolean speichern, Path vorschlag, String beschreibung, String... endungen) {
        if (SANDBOX) {
            FileDialog d = new FileDialog(fenster, titel, speichern ? FileDialog.SAVE : FileDialog.LOAD);
            if (vorschlag != null) {
                if (vorschlag.getParent() != null) {
                    d.setDirectory(vorschlag.getParent().toString());
                }
                d.setFile(vorschlag.getFileName().toString());
            }
            if (endungen.length > 0) {
                d.setFilenameFilter((ordner, name) -> List.of(endungen).contains(
                        name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)));
            }
            d.setVisible(true);
            return d.getFile() == null ? null : Path.of(d.getDirectory(), d.getFile());
        }
        JFileChooser w = new JFileChooser();
        if (vorschlag != null) {
            w.setSelectedFile(vorschlag.toFile());
        }
        if (endungen.length > 0) {
            w.setFileFilter(new FileNameExtensionFilter(beschreibung, endungen));
        }
        int r = speichern ? w.showSaveDialog(fenster) : w.showOpenDialog(fenster);
        return r == JFileChooser.APPROVE_OPTION ? w.getSelectedFile().toPath() : null;
    }

    /** Liest im Hintergrund (Texterkennung dauert Sekunden) und füllt danach das Formular. */
    void laden(Path pfad) {
        original = null;
        erzeugen.setEnabled(false);
        ordnerOeffnen.setVisible(false);
        markierungenLoeschen();
        datei.setText(pfad.getFileName().toString());
        meldung.setForeground(INK_500);
        meldung.setText("Rechnung wird gelesen … (bei Scans mit Texterkennung, das dauert einige Sekunden)");
        String eigenePlz = plz.getText().strip();
        new SwingWorker<RechnungsLeser.Angaben, Void>() {
            private byte[] pdf;

            @Override
            protected RechnungsLeser.Angaben doInBackground() throws Exception {
                pdf = RechnungsLeser.alsPdf(Files.readAllBytes(pfad));
                return RechnungsLeser.lies(pdf, eigenePlz);
            }

            @Override
            protected void done() {
                originalPdf = pdf;
                try {
                    uebernehmen(get());
                    meldung.setText(korrekturenEinfuellen.isVisible()
                            ? "Für diese Rechnung sind Korrekturen gemerkt: «Gemerkte Korrekturen einfüllen»." : " ");
                } catch (Exception ex) {
                    Throwable grund = ex.getCause() != null ? ex.getCause() : ex;
                    leeren();
                    fehler(grund instanceof RechnungsLeser.KeinText ? grund.getMessage()
                            : "Die Datei liess sich nicht lesen: " + grund.getMessage());
                    if (pdf == null) {
                        return;
                    }
                }
                original = pfad;
                erzeugen.setEnabled(true);
                betrag.requestFocusInWindow();
            }
        }.execute();
    }

    private void leeren() {
        betrag.removeAllItems();
        betragHerkunft.setText(" ");
        for (JTextField t : List.of(zName, zStrasse, zHausnummer, zPlz, zOrt, referenz, mitteilung, rechnungsInfo)) {
            t.setText("");
        }
        zLand.setText("CH");
        referenzTyp.setSelectedIndex(0);
        rechnungsNummer = null;
        korrekturSchluessel = null;
        erkannt = Map.of();
        korrekturKnopfAktualisieren();
    }

    private void uebernehmen(RechnungsLeser.Angaben a) {
        leeren();
        String quelle = a.texterkennung() ? " (per Texterkennung, bitte genau prüfen)" : "";
        for (AmountExtractor.Candidate k : a.kandidaten()) {
            betrag.addItem(k.amount().toPlainString());
        }
        if (a.betrag() != null) {
            betrag.setSelectedItem(a.betrag().toPlainString());
            betragHerkunft.setForeground(INK_500);
            betragHerkunft.setText("gefunden in: „" + a.betragZeile() + "“" + quelle);
        } else {
            betrag.setSelectedItem("");
            betragHerkunft.setForeground(FEHLER);
            betragHerkunft.setText("Kein Rechnungstotal sicher erkannt – bitte Betrag eintragen oder auswählen." + quelle);
        }
        waehrung.setSelectedItem(a.waehrung());
        if (a.zahler() != null) {
            zName.setText(a.zahler().name());
            zStrasse.setText(a.zahler().strasse());
            zHausnummer.setText(a.zahler().hausnummer());
            zPlz.setText(a.zahler().plz());
            zOrt.setText(a.zahler().ort());
        }
        rechnungsNummer = a.rechnungsNummer();
        if (rechnungsNummer != null) {
            mitteilung.setText("Rechnung " + rechnungsNummer);
        }
        if (a.referenz() != null) {
            referenz.setText(a.referenz());
        }
        if (iban.getText().isBlank() && a.iban() != null) {
            iban.setText(a.iban());
        }
        korrekturSchluessel = Korrekturen.schluessel(a.iban(), a.zahler() == null ? null : a.zahler().name());
        erkannt = festeFelder();
        korrekturKnopfAktualisieren();
    }

    /** Baut die QR-Rechnung aus dem Formular. Leere Felder werden {@code null}, wie die Bibliothek es erwartet. */
    Bill rechnung() {
        Bill b = new Bill();
        b.setAccount(iban.getText().replace(" ", "").strip());
        b.setAmount(AmountExtractor.parseUserAmount(String.valueOf(betrag.getEditor().getItem())));
        b.setCurrency((String) waehrung.getSelectedItem());
        b.setCreditor(adresse(name, strasse, hausnummer, plz, ort, land));
        Address zahler = adresse(zName, zStrasse, zHausnummer, zPlz, zOrt, zLand);
        b.setDebtor(zahler.getName() == null && zahler.getTown() == null ? null : zahler);
        b.setUnstructuredMessage(leer(mitteilung.getText()));
        b.setBillInformation(leer(rechnungsInfo.getText()));
        b.getFormat().setLanguage((Language) sprache.getSelectedItem());
        String typ = referenzTyp.getSelectedIndex() == 0 ? null : (String) referenzTyp.getSelectedItem();
        Zahlteil.referenz(b, typ, referenz.getText(), rechnungsNummer);
        return b;
    }

    private static Address adresse(JTextField n, JTextField s, JTextField h, JTextField p, JTextField o, JTextField l) {
        Address a = new Address();
        a.setName(leer(n.getText()));
        a.setStreet(leer(s.getText()));
        a.setHouseNo(leer(h.getText()));
        a.setPostalCode(leer(p.getText()));
        a.setTown(leer(o.getText()));
        a.setCountryCode(leer(l.getText().toUpperCase()));
        return a;
    }

    private static String leer(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    void erzeugen() {
        if (original == null) {
            return;
        }
        markierungenLoeschen();
        try {
            Bill b = Zahlteil.pruefen(rechnung());
            byte[] neu = Zahlteil.anhaengen(originalPdf, b);
            Address c = b.getCreditor();
            new Empfaenger(c.getName(), nn(c.getStreet()), nn(c.getHouseNo()), c.getPostalCode(), c.getTown(),
                    c.getCountryCode(), b.getAccount()).speichern();
            ergebnis = Ausgabe.neben(original);
            if (SANDBOX) { // neben das Original darf die Sandbox nicht schreiben, ohne dass der Nutzer den Ort bestätigt
                ergebnis = dateiWaehlen("PDF mit QR-Zahlteil speichern", true, ergebnis, null);
                if (ergebnis == null) {
                    return;
                }
            }
            Files.write(ergebnis, neu);
            erfolg("Gespeichert: " + ergebnis.getFileName());
            ordnerOeffnen.setVisible(true);
            korrekturenMerken();
        } catch (Zahlteil.Ungueltig ex) {
            StringBuilder text = new StringBuilder("Bitte korrigieren:");
            ex.felder().forEach((feld, grund) -> {
                JComponent k = feldZu.get(feld);
                if (k != null) {
                    k.putClientProperty("JComponent.outline", "error");
                    k.setToolTipText(grund);
                }
                text.append(' ').append(feldName(feld)).append(": ").append(grund).append('.');
            });
            fehler(text.toString());
        } catch (IllegalArgumentException ex) {
            betrag.putClientProperty("JComponent.outline", "error");
            fehler("Der Betrag ist keine Zahl. Beispiel: 5'091.50");
        } catch (Exception ex) {
            fehler("Das PDF liess sich nicht erzeugen: " + ex.getMessage());
        }
    }

    /** Merkt, was der Benutzer gegenüber der Erkennung geändert hat; ein Fehler hier lässt das PDF gelten. */
    private void korrekturenMerken() {
        try {
            korrekturen.merken(korrekturSchluessel, erkannt, festeFelder());
            korrekturen.speichern();
            korrekturKnopfAktualisieren();
        } catch (Exception ex) {
            fehler("PDF gespeichert, aber die Korrekturen liessen sich nicht merken: " + ex.getMessage());
        }
    }

    private static String nn(String s) {
        return s == null ? "" : s;
    }

    private static String feldName(String feld) {
        return switch (feld) {
            case "account" -> "Konto";
            case "amount" -> "Betrag";
            case "currency" -> "Währung";
            case "reference", "referenceType" -> "Referenz";
            case "unstructuredMessage" -> "Mitteilung";
            case "billInformation" -> "Rechnungsinformationen";
            default -> (feld.startsWith("creditor") ? "Empfänger " : feld.startsWith("debtor") ? "Zahlungspflichtiger " : "")
                    + switch (feld.substring(feld.indexOf('.') + 1)) {
                case "name" -> "Name";
                case "street" -> "Strasse";
                case "houseNo" -> "Nr.";
                case "postalCode" -> "PLZ";
                case "town" -> "Ort";
                case "countryCode" -> "Land";
                default -> feld;
            };
        };
    }

    private void markierungenLoeschen() {
        for (JComponent k : feldZu.values()) {
            k.putClientProperty("JComponent.outline", null);
            k.setToolTipText(null);
        }
    }

    private void erfolg(String text) {
        meldung.setForeground(ERFOLG);
        meldung.setText(text);
    }

    private void fehler(String text) {
        meldung.setForeground(FEHLER);
        meldung.setText("<html>" + text.replace("<", "&lt;") + "</html>");
    }
}
