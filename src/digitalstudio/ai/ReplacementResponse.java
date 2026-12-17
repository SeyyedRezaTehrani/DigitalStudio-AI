package digitalstudio.ai;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

final class ReplacementResponse {
    private ReplacementResponse() {
    }

    static String parse(String response) {
        String json = response.trim();
        if (json.startsWith("```json") && json.endsWith("```")) {
            int newline = json.indexOf('\n');
            if (newline < 0 || newline > json.length() - 3) {
                return null;
            }
            json = json.substring(newline + 1, json.length() - 3).trim();
        }
        try {
            JsonElement value = new JsonParser().parse(json);
            if (!value.isJsonObject()) {
                return null;
            }
            JsonObject object = value.getAsJsonObject();
            JsonElement replacement = object.get("replacement");
            if (object.entrySet().size() == 1 && replacement != null && replacement.isJsonPrimitive()
                    && replacement.getAsJsonPrimitive().isString()) {
                return replacement.getAsString().replace("\r\n", "\n").replace('\r', '\n');
            }
        } catch (JsonParseException ignored) {
            return null;
        }
        return null;
    }
}
