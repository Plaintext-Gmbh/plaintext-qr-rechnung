/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sucht im Textlayer einer Rechnung den wahrscheinlichsten Rechnungsbetrag.
 * Bewertet wird nach Stichwort auf der Zeile (Total, Rechnungsbetrag, zu bezahlen …),
 * Abzug für Zwischensumme/MWST/Rabatt, Währungsangabe und Lage im Dokument.
 * Übernommen aus plaintext-qr-einzahlungsschein (Karte 1623).
 */
public final class AmountExtractor {

    /** Ein Kandidat, sortiert nach Wahrscheinlichkeit (bester zuerst). */
    public record Candidate(BigDecimal amount, String currency, int score, String line) {
    }

    /** Ergebnis: Kandidaten (bester zuerst) und ob der PDF überhaupt Text hatte. */
    public record Result(List<Candidate> candidates, String documentCurrency, boolean hasText) {
        public Candidate best() {
            return candidates.isEmpty() ? null : candidates.getFirst();
        }
    }

    // Tausender: ' ’ Leerzeichen, geschütztes Leerzeichen, Punkt oder Komma; Dezimalteil 2 Stellen oder .– / .-
    private static final Pattern AMOUNT = Pattern.compile(
            "(?<![\\d.,'’])(\\d{1,3}(?:['’\\u00a0\\u202f.,]\\d{3})+|\\d+)([.,])(\\d{2}|[-–—]{1,2})(?![\\d.,]*\\d)(?!\\s*(?:%|[Uu]hr\\b|h\\b))");
    // Ganzzahl nur direkt bei einer Währung: "CHF 120" / "120 CHF"
    private static final Pattern INT_WITH_CURRENCY = Pattern.compile(
            "(?:(?:CHF|SFr\\.?|Fr\\.|EUR|€)\\s?(\\d{1,3}(?:['’]\\d{3})+|\\d+)(?![\\d.,]))|(?:(?<![\\d.,'’])(\\d{1,3}(?:['’]\\d{3})+|\\d+)\\s?(?:CHF|Fr\\.|EUR|€)(?![A-Za-z]))");
    private static final Pattern CHF = Pattern.compile("\\bCHF\\b|\\bSFr\\.?|\\bFr\\.(?=\\s?\\d)", Pattern.CASE_INSENSITIVE);
    private static final Pattern EUR = Pattern.compile("\\bEUR\\b|€");

    private static final String[] STRONG = {
            "rechnungsbetrag", "zu bezahlen", "zu zahlen", "zahlbetrag", "zahlbar", "gesamtbetrag", "endbetrag",
            "totalbetrag", "rechnungstotal", "gesamttotal", "total", "amount due", "total due", "à payer", "montant dû",
            "fälliger betrag", "offener betrag", "gesamtsumme", "endsumme"};
    private static final String[] WEAK = {"betrag", "summe", "amount", "montant"};
    private static final String[] NEGATIVE = {
            "zwischensumme", "zwischentotal", "subtotal", "sub-total", "mwst", "mehrwertsteuer", "ust.", "ust ",
            "tva", "vat", "rabatt", "skonto", "anzahlung", "bereits bezahlt", "akonto", "exkl", "netto", "steuer",
            "porto", "versand", "einzelpreis", "stückpreis", "à-conto"};

    private AmountExtractor() {
    }

    public static Result fromText(String text) {
        String docCurrency = documentCurrency(text);
        String[] lines = text.split("\\R");
        Map<BigDecimal, Candidate> best = new LinkedHashMap<>();
        Map<BigDecimal, Integer> seen = new LinkedHashMap<>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String lower = line.toLowerCase(Locale.ROOT);
            String prevLower = i > 0 ? lines[i - 1].toLowerCase(Locale.ROOT) : "";
            List<BigDecimal> amounts = amountsIn(line);
            for (BigDecimal amount : amounts) {
                if (amount.signum() <= 0) {
                    continue;
                }
                int score = keywordScore(lower) * 2 + keywordScore(prevLower) / 2;
                String lineCurrency = lineCurrency(line);
                if (lineCurrency != null) {
                    score += 2;
                }
                score += (int) Math.round(3.0 * i / Math.max(1, lines.length)); // Totale stehen meist unten
                seen.merge(amount, 1, Integer::sum);
                Candidate c = new Candidate(amount, lineCurrency != null ? lineCurrency : docCurrency, score, line.strip());
                best.merge(amount, c, (a, b) -> b.score() >= a.score() ? b : a);
            }
        }
        List<Candidate> list = new ArrayList<>();
        for (Candidate c : best.values()) {
            int repeat = Math.min(3, seen.get(c.amount()) - 1); // derselbe Betrag mehrfach = eher das Total
            list.add(new Candidate(c.amount(), c.currency(), c.score() + repeat, c.line()));
        }
        list.sort(Comparator.comparingInt(Candidate::score).reversed()
                .thenComparing(Candidate::amount, Comparator.reverseOrder()));
        return new Result(List.copyOf(list), docCurrency, !text.isBlank());
    }

    private static int keywordScore(String lower) {
        for (String n : NEGATIVE) {
            if (lower.contains(n) && !lower.contains("inkl")) {
                return -8;
            }
        }
        for (String s : STRONG) {
            if (lower.contains(s)) {
                return 10;
            }
        }
        for (String w : WEAK) {
            if (lower.contains(w)) {
                return 4;
            }
        }
        return 0;
    }

    static List<BigDecimal> amountsIn(String line) {
        List<BigDecimal> result = new ArrayList<>();
        Matcher m = AMOUNT.matcher(line);
        while (m.find()) {
            String intPart = m.group(1).replaceAll("\\D", "");
            String dec = m.group(3).chars().allMatch(Character::isDigit) ? m.group(3) : "00";
            result.add(new BigDecimal(intPart + "." + dec));
        }
        if (result.isEmpty()) {
            Matcher n = INT_WITH_CURRENCY.matcher(line);
            while (n.find()) {
                String g = n.group(1) != null ? n.group(1) : n.group(2);
                result.add(new BigDecimal(g.replaceAll("\\D", "")).setScale(2));
            }
        }
        return result;
    }

    /** Liest einen vom Benutzer eingegebenen Betrag ("1'234.50", "1234,5", "120.–"); leer = ohne Betrag. */
    public static BigDecimal parseUserAmount(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.strip().replaceAll("(?i)CHF|EUR|Fr\\.|€", "").strip().replaceAll("[-–—]+$", "00");
        List<BigDecimal> found = amountsIn(t);
        if (found.size() == 1) {
            return found.getFirst();
        }
        if (t.matches("\\d+")) {
            return new BigDecimal(t).setScale(2);
        }
        if (t.matches("\\d+[.,]\\d")) {
            return new BigDecimal(t.replace(',', '.')).setScale(2);
        }
        throw new IllegalArgumentException("Betrag nicht lesbar: " + s);
    }

    private static String lineCurrency(String line) {
        if (EUR.matcher(line).find()) {
            return "EUR";
        }
        return CHF.matcher(line).find() ? "CHF" : null;
    }

    private static String documentCurrency(String text) {
        long eur = EUR.matcher(text).results().count();
        long chf = CHF.matcher(text).results().count();
        return eur > chf ? "EUR" : "CHF";
    }
}
