/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import net.codecrete.qrbill.canvas.PDFCanvas;
import net.codecrete.qrbill.generator.Bill;
import net.codecrete.qrbill.generator.OutputSize;
import net.codecrete.qrbill.generator.Payments;
import net.codecrete.qrbill.generator.QRBill;
import net.codecrete.qrbill.generator.SeparatorType;
import net.codecrete.qrbill.generator.ValidationMessage;
import net.codecrete.qrbill.generator.ValidationResult;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Prüft die QR-Rechnung nach SIX-Standard (Bibliothek SwissQRBill) und hängt den Zahlteil als neue
 * letzte A4-Seite an. Das Original wird nicht verändert, der Aufrufer schreibt in eine neue Datei.
 */
public final class Zahlteil {

    /** Die Angaben ergeben keine gültige QR-Rechnung; je Feld (Schlüssel wie {@code creditor.name}) eine Meldung. */
    public static final class Ungueltig extends Exception {
        private final Map<String, String> felder;

        Ungueltig(Map<String, String> felder) {
            super(String.join(" ", felder.values()));
            this.felder = felder;
        }

        public Map<String, String> felder() {
            return felder;
        }
    }

    private static final Map<String, String> MELDUNG = Map.ofEntries(
            Map.entry("field_value_missing", "fehlt"),
            Map.entry("account_iban_invalid", "IBAN ungültig (Prüfziffer oder Länge)"),
            Map.entry("account_iban_not_from_ch_or_li", "nur IBAN aus der Schweiz oder Liechtenstein"),
            Map.entry("currency_not_chf_or_eur", "nur CHF oder EUR"),
            Map.entry("amount_outside_valid_range", "Betrag muss zwischen 0.01 und 999'999'999.99 liegen"),
            Map.entry("ref_invalid", "Referenz ungültig (Prüfziffer)"),
            Map.entry("qr_ref_missing", "eine QR-IBAN verlangt eine QR-Referenz"),
            Map.entry("cred_ref_invalid_use_for_qr_iban", "mit QR-IBAN ist nur eine QR-Referenz zulässig"),
            Map.entry("qr_ref_invalid_use_for_non_qr_iban", "eine QR-Referenz verlangt eine QR-IBAN"),
            Map.entry("country_code_invalid", "Ländercode mit zwei Buchstaben, z.B. CH"),
            Map.entry("field_value_too_long", "zu lang"),
            Map.entry("additional_info_too_long", "Mitteilung und Rechnungsinformationen zusammen höchstens 140 Zeichen"),
            Map.entry("bill_info_invalid", "Rechnungsinformationen müssen mit // beginnen"));

    private Zahlteil() {
    }

    /**
     * Setzt die Referenz: eine eingegebene unverändert; leer bei QR-IBAN eine neue QR-Referenz aus der
     * Rechnungsnummer (sonst Zeitstempel); bei SCOR eine Creditor Reference. NON = keine.
     */
    public static void referenz(Bill bill, String typ, String eingabe, String rechnungsNummer) {
        String ref = eingabe == null ? "" : eingabe.replace(" ", "");
        String basis = rechnungsNummer == null ? "" : rechnungsNummer.replaceAll("\\D", "");
        if (basis.isEmpty() || basis.length() > 20) {
            basis = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMddHHmmssSSS"));
        }
        if (!ref.isEmpty()) {
            bill.setReference(ref);
        } else if (Bill.REFERENCE_TYPE_QR_REF.equals(typ) || Payments.isQRIBAN(bill.getAccount())) {
            bill.createAndSetQRReference(basis);
        } else if (Bill.REFERENCE_TYPE_CRED_REF.equals(typ)) {
            bill.createAndSetCreditorReference(basis);
        } else {
            bill.setReference(null);
        }
    }

    /** Validiert nach SIX-Standard; liefert die bereinigte Rechnung (Leerzeichen, Gross-/Kleinschreibung). */
    public static Bill pruefen(Bill bill) throws Ungueltig {
        bill.getFormat().setOutputSize(OutputSize.A4_PORTRAIT_SHEET);
        bill.getFormat().setSeparatorType(SeparatorType.DASHED_LINE_WITH_SCISSORS);
        ValidationResult r = QRBill.validate(bill);
        if (r.hasErrors()) {
            Map<String, String> felder = new LinkedHashMap<>();
            for (ValidationMessage m : r.getValidationMessages()) {
                if (m.getType() == ValidationMessage.Type.ERROR) {
                    felder.merge(m.getField(), MELDUNG.getOrDefault(m.getMessageKey(), m.getMessageKey()),
                            (a, b) -> a + ", " + b);
                }
            }
            throw new Ungueltig(felder);
        }
        return r.getCleanedBill();
    }

    public static byte[] anhaengen(byte[] original, Bill bill) throws IOException {
        try (PDFCanvas canvas = new PDFCanvas(original, PDFCanvas.NEW_PAGE_AT_END)) {
            QRBill.draw(bill, canvas);
            return canvas.toByteArray();
        }
    }
}
