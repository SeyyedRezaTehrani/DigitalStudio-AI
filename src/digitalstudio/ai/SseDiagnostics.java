package digitalstudio.ai;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

/** Opt-in structural diagnostics. Keep the beginning and the most recent events. */
final class SseDiagnostics implements Closeable {
    private static final int LIMIT = 512 * 1024;
    private static final int HEAD_LIMIT = 128 * 1024;
    private static final int TAIL_LIMIT = LIMIT - HEAD_LIMIT - 1024;
    private final BufferedWriter out;
    private final Deque<byte[]> tail = new ArrayDeque<>();
    private int headBytes, tailBytes;
    private long omitted;
    private boolean closed, buffering;
    private SseDiagnostics(BufferedWriter out) { this.out = out; }
    static Path folder() { return Paths.get(System.getProperty("user.home"), ".digitalstudio-ai", "diagnostics"); }
    static SseDiagnostics open(boolean enabled) throws IOException {
        if (!enabled) return new SseDiagnostics(null);
        Path dir = Files.createDirectories(folder());
        Path file = Files.createTempFile(dir, "sse-", ".log");
        return new SseDiagnostics(Files.newBufferedWriter(file, StandardCharsets.UTF_8));
    }
    synchronized void event(String safe) {
        if (closed || out == null) return;
        String line = Instant.now() + " " + safe + "\n";
        byte[] data = line.getBytes(StandardCharsets.UTF_8);
        try {
            if (!buffering && headBytes + data.length <= HEAD_LIMIT) {
                out.write(line); headBytes += data.length; out.flush(); return;
            }
            buffering = true;
            if (data.length > TAIL_LIMIT) { omitted++; return; }
            while (tailBytes + data.length > TAIL_LIMIT) {
                tailBytes -= tail.removeFirst().length; omitted++;
            }
            tail.addLast(data); tailBytes += data.length;
        } catch (IOException e) { close(); }
    }
    public synchronized void close() {
        if (closed) return;
        closed = true;
        if (out != null) {
            try {
                if (omitted > 0) out.write("[diagnostic middle omitted: " + omitted + " lines; recent events retained]\n");
                for (byte[] data : tail) out.write(new String(data, StandardCharsets.UTF_8));
            } catch (IOException ignored) {
            } finally {
                tail.clear(); tailBytes = 0;
                try { out.close(); } catch (IOException ignored) {}
            }
        }
    }
}
