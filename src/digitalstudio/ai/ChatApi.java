package digitalstudio.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.function.Consumer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class ChatApi {
    private static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;

    private ChatApi() {
    }

    static boolean isLoopbackHost(String host) {
        return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
                || "[::1]".equals(host);
    }

    static URL endpoint(String baseUrl) throws MalformedURLException {
        URL base = new URL(baseUrl.trim());
        String host = base.getHost();
        boolean loopback = isLoopbackHost(host);
        boolean https = "https".equalsIgnoreCase(base.getProtocol());
        boolean localHttp = "http".equalsIgnoreCase(base.getProtocol()) && loopback;
        if ((!https && !localHttp) || host.isEmpty() || base.getUserInfo() != null
                || base.getQuery() != null || base.getRef() != null) {
            throw new MalformedURLException("Use an HTTPS API base URL or HTTP on localhost.");
        }
        String basePath = base.getPath().replaceFirst("/+$", "");
        String path = basePath.endsWith("/chat/completions")
                ? basePath : basePath + "/chat/completions";
        return new URL(base.getProtocol(), host, base.getPort(), path);
    }

    static ChatResult complete(URL endpoint, String model, String apiKey, String instruction,
                           String selection, boolean stream, StreamingRequest control, Consumer<String> chunks) throws IOException {
        try (SseDiagnostics diag = SseDiagnostics.open(false)) {
            return complete(endpoint, model, apiKey, instruction, selection, stream, control, chunks, diag);
        }
    }

    static ChatResult complete(URL endpoint, String model, String apiKey, String instruction,
                           String selection, boolean stream, StreamingRequest control, Consumer<String> chunks,
                           SseDiagnostics diag) throws IOException {
        diag.event("request start stream=" + stream + " local=" + isLoopbackHost(endpoint.getHost()));
        JsonObject userMessage = new JsonObject();
        userMessage.addProperty("role", "user");
        userMessage.addProperty("content", selection.isEmpty() ? instruction
                : instruction + "\n\nText supplied from the editor:\n" + selection);
        JsonArray messages = new JsonArray();
        messages.add(userMessage);
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.add("messages", messages);
        body.addProperty("stream", stream);
        byte[] request = body.toString().getBytes(StandardCharsets.UTF_8);

        control.check();
        HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
        try {
            control.attach(connection);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(90000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            if (!apiKey.isEmpty()) {
                connection.setRequestProperty("Authorization", "Bearer " + apiKey);
            }
            control.check();
            connection.setFixedLengthStreamingMode(request.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(request);
            }
            int status = connection.getResponseCode();
            String contentType = connection.getContentType();
            diag.event("http status=" + status + " sse=" + (contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).contains("text/event-stream")));
            if (status < 200 || status >= 300) {
                throw new IOException(errorMessage(status));
            }
            try (InputStream input = connection.getInputStream()) {
                if (stream && connection.getContentType()!=null && connection.getContentType().toLowerCase(java.util.Locale.ROOT).contains("text/event-stream")) return readStream(input, control, chunks, diag);
                ChatResult reply=readReply(readLimited(input));
                control.check(); chunks.accept(reply.text); diag.event("non-stream result complete=" + reply.isComplete()); return reply;
            }
        } catch (IOException | RuntimeException e) {
            diag.event("request failed cancelled=" + control.cancelled());
            throw e;
        } finally {
            diag.event("request end cancelled=" + control.cancelled());
            control.detach(connection);
            connection.disconnect();
        }
    }

    static String models(URL chat, String key) throws IOException {
        URL url=new URL(chat.toString().substring(0,chat.toString().length()-"/chat/completions".length())+"/models");
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        try {
            c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(15000);
            if(!key.isEmpty()) c.setRequestProperty("Authorization","Bearer "+key);
            int status=c.getResponseCode(); if(status<200||status>=300) throw new IOException(errorMessage(status));
            try(InputStream in=c.getInputStream()) {
                JsonArray data=new JsonParser().parse(readLimited(in)).getAsJsonObject().getAsJsonArray("data");
                if(data==null) throw new IOException("No model list returned.");
                StringBuilder b=new StringBuilder();
                for(JsonElement e:data) if(e.isJsonObject() && e.getAsJsonObject().has("id")) b.append(e.getAsJsonObject().get("id").getAsString()).append('\n');
                return b.toString();
            }
        } finally { c.disconnect(); }
    }
    static ChatResult readStream(InputStream in, StreamingRequest control, Consumer<String> chunks) throws IOException {
        try (SseDiagnostics diag = SseDiagnostics.open(false)) {
            return readStream(in, control, chunks, diag);
        }
    }
    static ChatResult readStream(InputStream in, StreamingRequest control, Consumer<String> chunks, SseDiagnostics diag) throws IOException {
        int event = 0;
        StringBuilder all=new StringBuilder(); String finishReason=null; int bytes=0;
        BufferedReader reader=new BufferedReader(new InputStreamReader(new FilteredInput(in),StandardCharsets.UTF_8));
        String line;
        while((line=reader.readLine())!=null) {
            control.check();
            if(!line.startsWith("data:")) { if (!line.isEmpty()) diag.event("non-data SSE line chars=" + line.length()); continue; }
            event++;
            String payload=line.substring(5).trim();
            if("[DONE]".equals(payload)) { diag.event("event=" + event + " DONE previousFinish=" + safeReason(finishReason)); break; }
            diag.event("event=" + event + " payloadChars=" + payload.length());
            try {
                JsonObject obj=new JsonParser().parse(payload).getAsJsonObject();
                if(obj.has("error")) { diag.event("provider error object present"); }
                if(obj.has("error")) throw new IOException("Provider returned a streaming error.");
                JsonArray choices=obj.getAsJsonArray("choices");
                diag.event("event=" + event + " choices=" + (choices == null ? -1 : choices.size()) + " usagePresent=" + obj.has("usage"));
                if(choices==null||choices.size()==0) continue;
                if(choices.size()!=1) throw new IOException("Unexpected multiple streaming choices.");
                JsonObject choice=choices.get(0).getAsJsonObject();
                diag.event("event=" + event + " previousFinish=" + safeReason(finishReason)
                        + " finish=" + reasonField(choice.get("finish_reason")) + " " + deltaShape(choice.get("delta")));
                if (finishReason != null) {
                    if (isTrailingMetadata(choice, finishReason)) {
                        diag.event("event=" + event + " accept=trailing_terminal_metadata");
                        continue;
                    }
                    diag.event("reject=choice_after_terminal");
                    throw new IOException("Unexpected data after terminal streaming choice.");
                }
                JsonElement finish=choice.get("finish_reason");
                if(finish!=null&&!finish.isJsonNull()) {
                    if(!finish.isJsonPrimitive() || !finish.getAsJsonPrimitive().isString()) throw new IOException("Invalid finish_reason.");
                    String reason=finish.getAsString();
                    finishReason=reason;
                }
                JsonObject delta=choice.getAsJsonObject("delta");
                JsonElement content=delta==null?null:delta.get("content");
                if(content!=null&&content.isJsonPrimitive()&&content.getAsJsonPrimitive().isString()) {
                    String piece=content.getAsString(); bytes+=piece.getBytes(StandardCharsets.UTF_8).length;
                    if(bytes>MAX_RESPONSE_BYTES) throw new IOException("Response exceeded limit.");
                    all.append(piece); chunks.accept(piece);
                }
            } catch(JsonParseException|IllegalStateException|ClassCastException e) { throw new IOException("Invalid SSE response.",e); }
        }
        control.check();
        if(all.toString().trim().isEmpty()) throw new IOException("Empty streaming response.");
        diag.event("stream end events=" + event + " finish=" + safeReason(finishReason) + " contentBytes=" + bytes);
        return new ChatResult(all.toString(),finishReason);
    }
    // Tolerate empty terminal metadata without allowing further generated data.
    private static boolean isTrailingMetadata(JsonObject choice, String finishReason) {
        for (java.util.Map.Entry<String, JsonElement> field : choice.entrySet()) {
            String key = field.getKey();
            if (!"delta".equals(key) && !"finish_reason".equals(key)
                    && !"index".equals(key) && !("logprobs".equals(key) && field.getValue().isJsonNull())) return false;
            if ("index".equals(key)) {
                JsonElement index = field.getValue();
                if (!index.isJsonPrimitive() || !index.getAsJsonPrimitive().isNumber()
                        || !"0".equals(index.getAsString())) return false;
            }
        }
        JsonElement finish = choice.get("finish_reason");
        if (finish != null && !finish.isJsonNull()
                && (!finish.isJsonPrimitive() || !finish.getAsJsonPrimitive().isString()
                    || !finishReason.equalsIgnoreCase(finish.getAsString()))) return false;
        JsonElement delta = choice.get("delta");
        if (delta == null || delta.isJsonNull()) return true;
        if (!delta.isJsonObject()) return false;
        for (java.util.Map.Entry<String, JsonElement> field : delta.getAsJsonObject().entrySet()) {
            JsonElement value = field.getValue();
            if ("content".equals(field.getKey())) {
                if (!value.isJsonNull() && (!value.isJsonPrimitive()
                        || !value.getAsJsonPrimitive().isString()
                        || !value.getAsString().isEmpty())) return false;
            } else if ("role".equals(field.getKey())) {
                if (!value.isJsonNull() && (!value.isJsonPrimitive()
                        || !value.getAsJsonPrimitive().isString()
                        || !"assistant".equals(value.getAsString()))) return false;
            } else return false;
        }
        return true;
    }
    private static String safeReason(String value) {
        if (value == null) return "null";
        for (String known : new String[]{"stop", "length", "content_filter", "tool_calls", "function_call"})
            if (known.equalsIgnoreCase(value)) return known;
        return "unknown(chars=" + value.length() + ")";
    }
    private static String reasonField(JsonElement e) {
        if (e == null) return "absent";
        if (e.isJsonNull()) return "null";
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String v = e.getAsString();
            String normalized = safeReason(v);
            if (!normalized.startsWith("unknown")) return normalized + (v.equals(normalized) ? "(lowercase)" : "(other-case)");
            return normalized;
        }
        return "non-string";
    }
    private static String deltaShape(JsonElement e) {
        if (e == null) return "delta=absent";
        if (e.isJsonNull()) return "delta=null";
        if (!e.isJsonObject()) return "delta=non-object";
        JsonObject d = e.getAsJsonObject();
        JsonElement c = d.get("content");
        String content = c == null ? "absent" : c.isJsonNull() ? "null" :
                c.isJsonPrimitive() && c.getAsJsonPrimitive().isString() ? "string(chars=" + c.getAsString().length() + ")" : "non-string";
        return "deltaFields=" + d.entrySet().size() + " content=" + content
                + " rolePresent=" + d.has("role") + " reasoningPresent=" + (d.has("reasoning_content") || d.has("reasoning"))
                + " toolCallsPresent=" + d.has("tool_calls") + " functionCallPresent=" + d.has("function_call");
    }
    private static final class FilteredInput extends java.io.FilterInputStream {
        private int count;
        FilteredInput(InputStream in) { super(in); }
        private void add(int n) throws IOException { if(n>0 && (count+=n)>8*MAX_RESPONSE_BYTES) throw new IOException("SSE transport limit exceeded."); }
        public int read() throws IOException { int n=in.read(); add(n<0?0:1); return n; }
        public int read(byte[] b,int off,int len) throws IOException { int n=in.read(b,off,len); add(n); return n; }
    }
    private static String readLimited(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > MAX_RESPONSE_BYTES) {
                throw new IOException("The response exceeded the 2 MB limit.");
            }
            output.write(buffer, 0, count);
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    static ChatResult readReply(String json) throws IOException {
        try {
            JsonElement value = new JsonParser().parse(json);
            JsonArray choices = value.getAsJsonObject().getAsJsonArray("choices");
            if (choices != null && choices.size() == 1) {
                JsonObject choice=choices.get(0).getAsJsonObject();
                JsonElement finish=choice.get("finish_reason");
                String reason=finish!=null && finish.isJsonPrimitive() && finish.getAsJsonPrimitive().isString()?finish.getAsString():null;
                JsonObject message = choice.getAsJsonObject("message");
                JsonElement content = message == null ? null : message.get("content");
                if (content != null && content.isJsonPrimitive() && content.getAsJsonPrimitive().isString()
                        && !content.getAsString().trim().isEmpty()) {
                    return new ChatResult(content.getAsString(),reason);
                }
            }
        } catch (JsonParseException | IllegalStateException | ClassCastException ignored) {
            throw new IOException("The server did not return a valid chat completion.");
        }
        throw new IOException("The server returned no text reply. Check the endpoint and model.");
    }

    private static String errorMessage(int status) {
        switch (status) {
            case 401:
            case 403:
                return "HTTP " + status + ". Check the API key and provider access.";
            case 404:
                return "HTTP 404. Check the API base URL and model name.";
            case 429:
                return "HTTP 429. Check the provider's rate limit or credits.";
            default:
                return "HTTP " + status + ". Check the provider and API settings.";
        }
    }
}
