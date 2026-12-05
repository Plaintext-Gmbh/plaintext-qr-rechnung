/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import java.util.LinkedHashMap;
import java.util.Map;

/** Export/Import im Menü: Zahlungsempfänger und gemerkte Korrekturen in einer lesbaren JSON-Datei. */
record Daten(Empfaenger empfaenger, Korrekturen korrekturen) {

    /** Kennung im Export, damit beim Import keine fremde JSON-Datei durchrutscht. */
    /** Bleibt trotz neuem Namen: Desktop und iOS lesen dieselben Exporte (Karte 2719, mit 2718 abgestimmt). */
    static final String FORMAT = "qr-zahlteil-daten";

    String alsJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", FORMAT);
        m.put("version", 2);
        m.put("empfaenger", empfaenger.felder());
        m.put("korrekturen", korrekturen.alsMap());
        return JsonText.schreiben(m);
    }

    /**
     * Liest einen Export (Version 1 ohne Korrekturen oder 2) und prüft ihn wie das Formular.
     *
     * @throws IllegalArgumentException mit allen Gründen, lesbar für die Meldung
     */
    static Daten ausJson(String json) {
        if (!(JsonText.lesen(json) instanceof Map<?, ?> m) || !FORMAT.equals(m.get("format"))
                || !(m.get("empfaenger") instanceof Map<?, ?> e)) {
            throw new IllegalArgumentException("Die Datei ist kein Export von Plaintext QR-Rechnung (bzw. QR-Zahlteil).");
        }
        return new Daten(Empfaenger.ausMap(e), Korrekturen.ausMap(m.get("korrekturen")));
    }
}
