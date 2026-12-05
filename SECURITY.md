# Security Policy

Only the latest release receives fixes.

## Reporting a Vulnerability

1. **Do NOT** open a public GitHub issue.
2. Use GitHub's private vulnerability reporting ("Security" tab → "Report a vulnerability"), or send an
   email to **info@plaintext.ch** with a description, steps to reproduce and the potential impact.
3. You can expect an acknowledgement within a few working days.
4. Allow reasonable time for a fix before public disclosure.

## Design

Plaintext QR-Bill runs fully offline: it opens no network connections and sends no telemetry. Input files are
only read; the result is written to a new file next to the original. The payee data is stored locally in
`~/.plaintext-qr-rechnung/empfaenger.properties`.
