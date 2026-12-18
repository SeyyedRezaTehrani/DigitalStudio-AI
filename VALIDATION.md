# 0.8.5 validation

Based on 0.8.4 Diagnostics. Actual supplied log: event 786 stop; event 787 repeated stop with empty content and usage; rejected by old parser. Synthetic regression cases were added. Real Gson and DigitalStudio SDK are unavailable here; new protocol tests have not been executed. XML and archive integrity checked. Earlier validation below is historical.

# DigitalStudio AI 0.8.2 — validation

## Current release checks

- CoreRegression compiled with Java 8 target and ran successfully: 38 checks passed, including 24 added case-compatibility and rejection checks. A minimal Project stub was used for linking only.
- Both ChatApi response paths pass the original finish reason to ChatResult; no separate case-sensitive stop/length comparison remains.
- ProtocolRegression includes 12 additional streaming/non-streaming checks, not executed here because real Gson is unavailable.
- Full DigitalStudio SDK build, PasswordSafe, Windows BAT and integration testing remain unverified.

## Historical 0.8.1 validation (not rerun in full)


This update is based on the 0.8.0 With-Build archive. Plugin ID, target build 171, all registered actions, shortcuts, extensions, editor integration and the existing Undo command are retained. The source targets Java 8.

## Checks actually performed

- UTF-8 decoding of every delivered text file; README mojibake checks; XML parsing, version, original plugin ID, build range, action and extension comparison.
- Java 8 target compilation (`javac --release 8`) and execution of `CoreRegression`: **14 checks passed**. Covers Persian HTML, CRLF/CR, escaped HTML, completion flags and warning, cancellation, project rules absence, UTF-8, maximum size and malformed UTF-8. A minimal `Project` interface was used only for linking `ProjectRules`; no IDE functionality was exercised.
- Java 8 target compilation of the actual `AssistantPanel`, `AssistantSettings`, `CredentialStore`, and `ImprovementMode` with temporary mock dependencies; headless Swing regression: **13 checks passed**. Covers URL key clearing, immediate selection cancellation, old worker/new worker race, stale streaming chunks, current result retention, partial chat, incomplete replacement exclusion, simulated credential migration and last-profile protection. The mock password store and mock API do not verify real PasswordSafe or network behavior.
- Java 8 target compilation of `ChatApi`, `ChatResult`, `StreamingRequest`, `ReplacementResponse` and `ProtocolRegression` against temporary Gson API-shape stubs. This is a source/signature check only, not a Gson execution test.
- The delivered ZIP was tested for archive integrity and includes both build scripts.

## Not verified here

Actual DigitalStudio 171 SDK libraries, its Gson and PasswordSafe implementations, Windows PowerShell/BAT execution and GUI integration are not available in this environment. No complete plugin JAR has been compiled or tested. `ProtocolRegression` is included but has not been executed against real Gson. The existing editor and PasswordSafe SDK calls still require validation against the installed target.

## Run with your installation

Double-click `Build-Assistant.bat` to build. For the additional offline regression suite, use:

```powershell
.\Build-Assistant.ps1 -DigitalStudioHome 'D:\DigitalStudio' -RunTests
```

Or from cmd:

```bat
Build-Assistant.bat "D:\DigitalStudio" --test
```

Expected output: `build\DigitalStudio-AI.jar`. Tests do not call any external API. If compilation or testing fails, the new JAR is not published.

## Manual acceptance checks on the real IDE

1. Install the JAR, restart, and verify Source and embedded editor menus/shortcuts and all six modes.
2. Save two profiles, restart, verify key retrieval under the configured PasswordSafe policy. Edit a URL and verify the key clears; enter a new key and save. Verify the old credential is removed; delete a profile and confirm the last profile cannot be deleted.
3. Start a slow stream, load another editor selection and send a new request. Confirm only the new response is displayed. Stop a stream and confirm there is no Apply button for the incomplete result.
4. Check Code Review and Chat with token-limited streaming/non-streaming results. Verify partial text and warning. Check valid and invalid replacement responses and missing finish reason. Apply a valid diff, then undo. Change the document before Apply and verify rejection.
5. Preview with project rules on/off and confirm external request disclosure; test a network-backed project if relevant. Export Persian HTML; check RTL/LTR and file cleanup. Temporary reports are scheduled for deletion after 30 minutes and on JVM exit; abnormal termination can leave files behind.
6. Force a compile error after a successful build; verify no stale output JAR remains. Restore source and rebuild.

## 0.8.3 diagnostics checks
- Reconstructed user-provided 0.8.2 source dump; test files restored from previous supplied 0.8.2 ZIP, not the user’s ignored local tests.
- SseDiagnostics compiled with Java 8 target; independent smoke test passed for disabled logging, file creation, event writing and 512 KiB cap.
- Full SDK/Gson build and live provider tests not performed. Historical checks above were not rerun.
- Parser rejection intentionally retained.

## 0.8.4 diagnostic retention
- Compiled SseDiagnostics and DiagnosticRetentionTest with javac --release 8 and executed the test successfully: 20,000 simulated events, disabled logging, preserved header, omission marker, terminal and rejection lines, request end, and 523046-byte log below the 512 KiB cap.
- Strict SSE parser unchanged. Full DigitalStudio SDK build and provider test not performed.
