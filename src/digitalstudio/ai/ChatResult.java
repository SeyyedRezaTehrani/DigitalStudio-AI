package digitalstudio.ai;

/** A textual result is not necessarily a completed edit. */
final class ChatResult {
    final String text;
    final String finishReason;
    ChatResult(String text, String finishReason) {
        this.text = text;
        this.finishReason = finishReason;
    }
    boolean isComplete() { return "stop".equalsIgnoreCase(finishReason); }
    String warning() {
        if (isComplete()) return "";
        if ("length".equalsIgnoreCase(finishReason)) return "[Incomplete response: model token limit reached.]";
        return "[Incomplete response: no confirmed normal completion.]";
    }
}
