package digitalstudio.ai;
import java.awt.Desktop;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
final class HtmlReviewExporter {
 private static final java.util.concurrent.ScheduledExecutorService CLEANER =
     java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
      Thread t=new Thread(r,"DigitalStudio AI report cleanup"); t.setDaemon(true); return t;
     });
 static String escape(String s) { return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;"); }
 static String html(String text) {
  StringBuilder b=new StringBuilder("<!doctype html><html lang='fa' dir='rtl'><meta charset='utf-8'><meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; style-src 'unsafe-inline'\"><title>DigitalStudio AI Review</title><style>body{font:16px Tahoma,Arial,sans-serif;max-width:900px;margin:40px auto;padding:24px;line-height:1.9;background:#f6f7fa;color:#172033}main{background:white;padding:28px;border-radius:12px}p{white-space:pre-wrap;overflow-wrap:anywhere}pre{direction:ltr;text-align:left;background:#edf0f5;padding:16px;overflow:auto;white-space:pre-wrap}h2{border-bottom:1px solid #ddd}</style><main><h1>DigitalStudio AI — بررسی کد</h1>");
  boolean code=false;
  for(String line:text.replace("\r\n","\n").replace('\r','\n').split("\n",-1)) {
   if(line.trim().startsWith("```")) { b.append(code?"</pre>":"<pre>"); code=!code; }
   else if(code) b.append(escape(line)).append('\n');
   else if(line.startsWith("#")) b.append("<h2>").append(escape(line.replaceFirst("^#+\\s*", ""))).append("</h2>");
   else b.append("<p dir='auto'>").append(escape(line)).append("</p>");
  }
  if(code)b.append("</pre>"); return b.append("</main></html>").toString();
 }
 static void open(String text) throws IOException {
  if(!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) throw new IOException("Browser unavailable.");
  Path file=Files.createTempFile("digitalstudio-ai-review-", ".html");
  file.toFile().deleteOnExit();
  try {
   Files.write(file,html(text).getBytes(StandardCharsets.UTF_8));
   Desktop.getDesktop().browse(file.toUri());
   // Give the browser time to read the report, then remove it even if the IDE stays open.
   CLEANER.schedule(() -> { try { Files.deleteIfExists(file); } catch(IOException ignored) {} },
       30, java.util.concurrent.TimeUnit.MINUTES);
  } catch(IOException | RuntimeException e) {
   try { Files.deleteIfExists(file); } catch(IOException ignored) {}
   throw e;
  }
 }
}
