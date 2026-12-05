/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import com.formdev.flatlaf.json.Json;

import java.io.StringReader;
import java.util.Map;

/** Lesbares JSON für Export und gemerkte Korrekturen: Objekte mit Text- und Zahlwerten. Lesen über den Parser von FlatLaf. */
final class JsonText {

    private JsonText() {
    }

    static String schreiben(Object wert) {
        StringBuilder b = new StringBuilder();
        schreiben(b, wert, "");
        return b.append('\n').toString();
    }

    private static void schreiben(StringBuilder b, Object wert, String einzug) {
        if (wert instanceof Map<?, ?> m) {
            if (m.isEmpty()) {
                b.append("{}");
                return;
            }
            b.append('{');
            String trenner = "\n";
            for (Map.Entry<?, ?> e : m.entrySet()) {
                b.append(trenner).append(einzug).append("  ");
                text(b, String.valueOf(e.getKey()));
                b.append(": ");
                schreiben(b, e.getValue(), einzug + "  ");
                trenner = ",\n";
            }
            b.append('\n').append(einzug).append('}');
        } else if (wert instanceof Number n) {
            b.append(n);
        } else {
            text(b, wert == null ? "" : wert.toString());
        }
    }

    private static void text(StringBuilder b, String s) {
        b.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        b.append('"');
    }

    /** @throws IllegalArgumentException wenn der Text kein gültiges JSON ist */
    static Object lesen(String json) {
        try {
            return Json.parse(new StringReader(json));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Die Datei ist kein gültiges JSON (" + ex.getMessage() + ").");
        }
    }
}
