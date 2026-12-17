# DigitalStudio AI 0.5.0

Single-file demo for DigitalStudio build `IC-171.3780.107` and Java 8.

- Install the release JAR using **Settings → Plugins → Install plugin from disk**, then restart DigitalStudio.
- In the editor, select text and choose **Send Selection to DigitalStudio AI**. To improve the complete file, choose **Send Whole File to DigitalStudio AI** in the editor or Project menu.
- Configure an OpenAI-compatible API URL and model. Leave the key blank for a local provider that does not require one.
- Choose **Suggest improvement**. A blank instruction requests readability improvements that preserve behavior. **Open diff when ready** controls whether the file comparison opens automatically.
- Review the full file diff and click **Apply replacement**. The plugin checks that the original document has not changed. The operation supports the IDE Undo command and uses the IDE's regular saving behavior.
- The demo sends one file or selection per request, up to 24,000 Java characters. It does not write additional files. API settings are held in memory for the panel session.

To build from source on Windows, run `.\Build-Assistant.ps1` from the extracted source directory with a JDK that supports `--release 8` available on PATH. The script uses `D:\DigitalStudio\lib` by default. Pass `-DigitalStudioHome` to use another installation path. The result is `build\DigitalStudio-AI.jar`.
