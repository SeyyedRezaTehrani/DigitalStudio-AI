package digitalstudio.ai;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.StringReader;
import java.io.IOException;

final class ReplacementResponse {
    private ReplacementResponse() {}

    // Older Gson readers can accept unescaped control characters in strings.
    private static boolean validStringEscapes(String json) {
        boolean quoted=false, escaped=false;
        for(int i=0;i<json.length();i++) {
            char c=json.charAt(i);
            if(quoted && c<0x20) return false;
            if(escaped) {
                escaped=false;
                if(c=='u') {
                    if(i+4>=json.length()) return false;
                    for(int j=1;j<=4;j++) {
                        char h=json.charAt(i+j);
                        if(!((h>='0'&&h<='9')||(h>='a'&&h<='f')||(h>='A'&&h<='F'))) return false;
                    }
                    i+=4;
                } else if("\"\\/bfnrt".indexOf(c)<0) return false;
            } else if(quoted && c=='\\') escaped=true;
            else if(c=='"') quoted=!quoted;
        }
        return !quoted && !escaped;
    }

    static String parse(String response) {
        String json = response.trim();
        if (json.startsWith("```json") && json.endsWith("```")) {
            int newline = json.indexOf('\n');
            if (newline < 0 || !json.substring(0,newline).trim().equals("```json")) return null;
            json = json.substring(newline + 1, json.length() - 3).trim();
        }
        if(!validStringEscapes(json)) return null;
        // Unlike JsonParser, this does not enable lenient parsing. Reject duplicate
        // fields, non-string values, extra properties and trailing content.
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setLenient(false);
            reader.beginObject();
            if (!reader.hasNext() || !"replacement".equals(reader.nextName())
                    || reader.peek() != JsonToken.STRING) return null;
            String value = reader.nextString();
            if (reader.hasNext()) return null;
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT || value.trim().isEmpty()
                    || value.indexOf('\0') >= 0) return null;
            return value.replace("\r\n", "\n").replace('\r', '\n');
        } catch (IOException | IllegalStateException ignored) {
            return null;
        }
    }
}
