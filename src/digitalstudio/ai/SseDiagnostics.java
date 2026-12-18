package digitalstudio.ai;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;

/** Opt-in structural diagnostics. Never writes raw payloads or credentials. */
final class SseDiagnostics implements Closeable {
    private static final int LIMIT = 512 * 1024;
    private final BufferedWriter out;
    private int size;
    private boolean closed;
    private SseDiagnostics(BufferedWriter out) { this.out = out; }
    static Path folder() { return Paths.get(System.getProperty("user.home"), ".digitalstudio-ai", "diagnostics"); }
    static SseDiagnostics open(boolean enabled) throws IOException {
        if (!enabled) return new SseDiagnostics(null);
        Path dir = Files.createDirectories(folder());
        Path file = Files.createTempFile(dir, "sse-", ".log");
        return new SseDiagnostics(Files.newBufferedWriter(file, StandardCharsets.UTF_8));
    }
    synchronized void event(String safe) {
        if (closed || out == null || size >= LIMIT) return;
        String line = Instant.now() + " " + safe + "\n";
        try {
            int n = line.getBytes(StandardCharsets.UTF_8).length;
            if (size + n > LIMIT - 128) {
                out.write("[diagnostic size limit reached]\n"); size = LIMIT;
            } else { out.write(line); size += n; }
            out.flush();
        } catch (IOException e) { close(); }
    }
    public synchronized void close() {
        if (closed) return;
        closed = true;
        if (out != null) try { out.close(); } catch (IOException ignored) {}
    }
}
