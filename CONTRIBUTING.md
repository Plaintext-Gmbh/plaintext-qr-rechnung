# Contributing to Plaintext QR-Bill

Issues and pull requests are welcome.

- **Bugs:** open a [GitHub issue](https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung/issues) with steps to
  reproduce. **Never attach a real invoice** – it contains personal data. Describe the layout or attach an
  invoice with invented data.
- **Security issues:** see [SECURITY.md](SECURITY.md), not a public issue.
- **Pull requests:** branch from `master`, run `mvn verify` (UI test: `xvfb-run mvn verify`), open the PR
  against `master`. The `build` workflow tests and packages on Windows, macOS and Linux.
- **Test data:** invented names and addresses only; IBANs from the SIX examples
  (`CH93 0076 2011 6238 5295 7`, QR-IBAN `CH44 3199 9123 0008 8901 2`).
- **Code:** domain terms and the UI are German (`Zahlteil`, `Empfaenger`, `Rechnung`); keep that where you touch
  it. Comments that mention "Karte NNN" refer to the maintainers' internal board – the sentence next to the
  number is what matters.
- No network access, no telemetry: that is a feature, please keep it.

By contributing, you agree that your contributions will be licensed under the MPL 2.0.
