# DigitalStudio AI 0.8.7 validation

Baseline: actual 0.8.6 source directory. Java target: 8; IDE target: IC-171.3780.107.

## Executed locally
- CoreRegression: 55 checks passed (38 existing + 17 new mode/prompt checks). Compiled with javac --release 8. Minimal compile-only stand-ins for Project and SelectionTarget were used; no IDE behavior was simulated or tested.
- DiagnosticRetentionTest: passed disabled logging, head/tail retention and new synthetic replacement/diff/apply markers. Output 523268 bytes, below 524288 bytes.
- Static checks: unified send handler, mode routing, XML parsing, version, original plugin ID/vendor/actions, unchanged JSON-only transport/settings/cancellation/replacement validation/credential store/selection safety, UTF-8 source.
- Source archive integrity checked after packaging.

## Not executed
- Full compile against real DigitalStudio SDK and Gson; ProtocolRegression; actual Windows BAT/PowerShell execution; native diff display, Apply and IDE Undo; live API request. No JAR supplied. The mode/diagnostic tests do not establish end-to-end IDE compatibility.

## Decisions and limitations
- Keep editor shortcut and context action, using unified request handler; Chat switches to Smart Improve when the explicit improvement shortcut is used.
- Automatic diff defaults to enabled, but the existing opt-out remains. Manual-only/pasted inputs without editor target display code for manual use. Chat and Code Review are text-only.
- Strict explicit stop, exact JSON replacement, unchanged writable target and user confirmation remain required. No semantic correctness guarantee.
- Opt-in diagnostics contain structural markers and random request IDs, not payload text or credentials. Manual retry is a separate correlated log. Diagnostic file writes are bounded but synchronous; failure to open logging does not stop the request. Cancellation closes the active log immediately; remote generation may continue.

## Windows acceptance checks
Run Build-Assistant.bat "D:\DigitalStudio" --test. Install the generated JAR and restart. Load a writable selection, choose Smart Improve or Format, leave Open diff when ready enabled and click Send to model. Verify the proposed changes, cancel once, reopen Review diff, apply and Undo. Repeat with Chat, Code Review, pasted text, invalid JSON, unchanged replacement, stale document and Stop. Verify diagnostics contain the relevant success/skipped/error markers without source code or keys.
