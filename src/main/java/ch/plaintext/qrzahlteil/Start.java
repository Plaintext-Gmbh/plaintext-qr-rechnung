/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import net.codecrete.qrbill.generator.Address;
import net.codecrete.qrbill.generator.Bill;
import net.codecrete.qrbill.generator.Language;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Ein Fenster: Rechnung (PDF oder Scan) hineinziehen, alle Felder der QR-Rechnung prüfen und korrigieren,
 * PDF mit Zahlteil als letzter Seite erzeugen. Kein Netzzugriff, keine Telemetrie; die Rechnungen
 * enthalten Daten Dritter.
 */
public final class Start {

    private static final Color FEHLER = new Color(170, 0, 0);

    final JFrame fenster = new JFrame("QR-Zahlteil");
    private final JLabel ablage = new JLabel(
            "<html><center><b>Rechnung hierher ziehen</b> (PDF oder Scan als Bild)<br>oder hier klicken</center></html>",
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
    private final Border normalRand = new JTextField().getBorder();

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
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignoriert) {
                // Standard-Aussehen genügt
            }
            Start s = new Start();
            s.zeigen();
            if (args.length > 0) {
                s.laden(Path.of(args[0])); // Datei aufs Programmsymbol gezogen
            }
        });
    }

    void zeigen() {
        try {
            Empfaenger e = Empfaenger.laden();
            iban.setText(e.iban());
            name.setText(e.name());
            strasse.setText(e.strasse());
            hausnummer.setText(e.hausnummer());
            plz.setText(e.plz());
            ort.setText(e.ort());
            land.setText(e.land());
        } catch (Exception ex) {
            fehler("Die gespeicherten Empfängerdaten liessen sich nicht lesen: " + ex.getMessage());
        }

        ablage.setPreferredSize(new Dimension(560, 90));
        ablage.setBorder(BorderFactory.createDashedBorder(Color.GRAY, 2, 6, 4, true));
        ablage.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        ablage.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent ev) {
                waehlen();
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
        JPanel f = new JPanel(new GridBagLayout());
        f.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        int y = 0;
        y = zeile(f, y, "Datei", datei);
        y = kopf(f, y, "Zahlung");
        y = zeile(f, y, "Betrag / Währung", paar(betrag, waehrung));
        betragHerkunft.setFont(betragHerkunft.getFont().deriveFont(Font.ITALIC, 11f));
        y = zeile(f, y, "", betragHerkunft);
        y = kopf(f, y, "Zahlungsempfänger (wird gemerkt)");
        y = zeile(f, y, "Konto (IBAN / QR-IBAN)", iban);
        y = zeile(f, y, "Name", name);
        y = zeile(f, y, "Strasse / Nr.", paar(strasse, hausnummer));
        y = zeile(f, y, "PLZ / Ort", paar(plz, ort));
        y = zeile(f, y, "Land", land);
        y = kopf(f, y, "Zahlungspflichtiger (leer = von Hand auszufüllen)");
        y = zeile(f, y, "Name", zName);
        y = zeile(f, y, "Strasse / Nr.", paar(zStrasse, zHausnummer));
        y = zeile(f, y, "PLZ / Ort", paar(zPlz, zOrt));
        y = zeile(f, y, "Land", zLand);
        y = kopf(f, y, "Referenz und Zusätzliche Informationen");
        y = zeile(f, y, "Referenzart", referenzTyp);
        y = zeile(f, y, "Referenz (leer = neu)", referenz);
        y = zeile(f, y, "Mitteilung", mitteilung);
        y = zeile(f, y, "Rechnungsinformationen", rechnungsInfo);
        y = zeile(f, y, "Sprache des Zahlteils", sprache);

        erzeugen.setEnabled(false);
        erzeugen.addActionListener(ev -> erzeugen());
        ordnerOeffnen.setVisible(false);
        ordnerOeffnen.addActionListener(ev -> {
            try {
                Desktop.getDesktop().open(ergebnis.getParent().toFile());
            } catch (Exception ex) {
                fehler("Der Ordner liess sich nicht öffnen: " + ergebnis.getParent());
            }
        });
        JPanel unten = new JPanel(new BorderLayout(8, 4));
        JPanel knoepfe = new JPanel();
        knoepfe.add(erzeugen);
        knoepfe.add(ordnerOeffnen);
        unten.add(knoepfe, BorderLayout.NORTH);
        unten.add(meldung, BorderLayout.SOUTH);

        JPanel inhalt = new JPanel(new BorderLayout(8, 8));
        inhalt.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        inhalt.add(ablage, BorderLayout.NORTH);
        JScrollPane rollen = new JScrollPane(f);
        rollen.setBorder(null);
        rollen.getVerticalScrollBar().setUnitIncrement(16);
        inhalt.add(rollen, BorderLayout.CENTER);
        inhalt.add(unten, BorderLayout.SOUTH);
        inhalt.setTransferHandler(ziehen);
        fenster.setContentPane(inhalt);
        fenster.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        fenster.pack();
        fenster.setLocationRelativeTo(null);
        fenster.setVisible(true);
    }

    private static JPanel paar(JComponent a, JComponent b) {
        JPanel p = new JPanel(new BorderLayout(6, 0));
        p.add(a, BorderLayout.CENTER);
        p.add(b, BorderLayout.EAST);
        return p;
    }

    private static int kopf(JPanel p, int y, String text) {
        JLabel k = new JLabel(text);
        k.setFont(k.getFont().deriveFont(Font.BOLD));
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = y;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(10, 4, 2, 4);
        p.add(k, c);
        return y + 1;
    }

    private static int zeile(JPanel p, int y, String text, JComponent feld) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = y;
        c.insets = new Insets(2, 4, 2, 4);
        c.anchor = GridBagConstraints.WEST;
        JLabel l = new JLabel(text);
        l.setLabelFor(feld);
        p.add(l, c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        p.add(feld, c);
        return y + 1;
    }

    private void waehlen() {
        JFileChooser w = new JFileChooser();
        w.setFileFilter(new FileNameExtensionFilter("Rechnungen (PDF, JPG, PNG, TIFF)", "pdf", "jpg", "jpeg", "png", "tif", "tiff"));
        if (w.showOpenDialog(fenster) == JFileChooser.APPROVE_OPTION) {
            laden(w.getSelectedFile().toPath());
        }
    }

    /** Liest im Hintergrund (Texterkennung dauert Sekunden) und füllt danach das Formular. */
    void laden(Path pfad) {
        original = null;
        erzeugen.setEnabled(false);
        ordnerOeffnen.setVisible(false);
        markierungenLoeschen();
        datei.setText(pfad.getFileName().toString());
        meldung.setForeground(Color.DARK_GRAY);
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
                    meldung.setText(" ");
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
    }

    private void uebernehmen(RechnungsLeser.Angaben a) {
        leeren();
        String quelle = a.texterkennung() ? " (per Texterkennung, bitte genau prüfen)" : "";
        for (AmountExtractor.Candidate k : a.kandidaten()) {
            betrag.addItem(k.amount().toPlainString());
        }
        if (a.betrag() != null) {
            betrag.setSelectedItem(a.betrag().toPlainString());
            betragHerkunft.setForeground(Color.DARK_GRAY);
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
            Files.write(ergebnis, neu);
            meldung.setForeground(new Color(0, 110, 50));
            meldung.setText("Gespeichert: " + ergebnis.getFileName());
            ordnerOeffnen.setVisible(true);
        } catch (Zahlteil.Ungueltig ex) {
            StringBuilder text = new StringBuilder("Bitte korrigieren:");
            ex.felder().forEach((feld, grund) -> {
                JComponent k = feldZu.get(feld);
                if (k != null) {
                    k.setBorder(BorderFactory.createLineBorder(FEHLER, 2));
                    k.setToolTipText(grund);
                }
                text.append(' ').append(feldName(feld)).append(": ").append(grund).append('.');
            });
            fehler(text.toString());
        } catch (IllegalArgumentException ex) {
            betrag.setBorder(BorderFactory.createLineBorder(FEHLER, 2));
            fehler("Der Betrag ist keine Zahl. Beispiel: 5'091.50");
        } catch (Exception ex) {
            fehler("Das PDF liess sich nicht erzeugen: " + ex.getMessage());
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
            if (k instanceof JTextField) {
                k.setBorder(normalRand);
            } else {
                k.setBorder(UIManager.getBorder("ComboBox.border"));
            }
            k.setToolTipText(null);
        }
    }

    private void fehler(String text) {
        meldung.setForeground(FEHLER);
        meldung.setText("<html>" + text.replace("<", "&lt;") + "</html>");
    }
}
