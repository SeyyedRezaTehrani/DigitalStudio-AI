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
            if (status < 200 || status >= 300) {
                throw new IOException(errorMessage(status));
            }
            try (InputStream input = connection.getInputStream()) {
                if (stream && connection.getContentType()!=null && connection.getContentType().toLowerCase(java.util.Locale.ROOT).contains("text/event-stream")) return readStream(input, control, chunks);
                ChatResult reply=readReply(readLimited(input));
                control.check(); chunks.accept(reply.text); return reply;
            }
        } finally {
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
        StringBuilder all=new StringBuilder(); String finishReason=null; int bytes=0;
        BufferedReader reader=new BufferedReader(new InputStreamReader(new FilteredInput(in),StandardCharsets.UTF_8));
        String line;
        while((line=reader.readLine())!=null) {
            control.check();
            if(!line.startsWith("data:")) continue;
            String payload=line.substring(5).trim();
            if("[DONE]".equals(payload)) break;
            try {
                JsonObject obj=new JsonParser().parse(payload).getAsJsonObject();
                if(obj.has("error")) throw new IOException("Provider returned a streaming error.");
                JsonArray choices=obj.getAsJsonArray("choices");
                if(choices==null||choices.size()==0) continue;
                if(choices.size()!=1) throw new IOException("Unexpected multiple streaming choices.");
                JsonObject choice=choices.get(0).getAsJsonObject();
                if(finishReason!=null) throw new IOException("Unexpected data after terminal streaming choice.");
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
        return new ChatResult(all.toString(),finishReason);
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
