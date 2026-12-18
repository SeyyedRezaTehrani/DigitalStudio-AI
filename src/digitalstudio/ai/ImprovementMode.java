package digitalstudio.ai;

enum ImprovementMode {
    SMART("Smart Improve", "Look for concrete correctness risks, duplication, unnecessary work and complex branches. "
            + "Make the smallest high-confidence substantive improvement. Avoid formatting-only edits. "
            + "If no safe improvement exists, return the original code unchanged."),
    FORMAT("Format", "Adjust only spacing, indentation and line wrapping. Preserve all tokens, comments, "
            + "string contents and significant whitespace."),
    REFACTOR("Refactor", "Simplify control flow, clarify local names and remove proven duplication. "
            + "Keep observable behavior and evaluation order intact."),
    OPTIMIZE("Optimize", "Reduce demonstrable repeated computation or allocation. Preserve ordering, precision, "
            + "side effects and service call semantics. Avoid speculative caching."),
    FIX("Fix Bugs", "Fix only demonstrated defects with a clear expected result. Check nulls, invalid inputs, "
            + "arithmetic and boundaries. Preserve unrelated behavior. Leave uncertain cases unchanged."),
    REVIEW("Code Review", "Review correctness, edge cases, maintainability and performance. Report findings in "
            + "severity order with code references, failure examples, suggested fixes and tests. Distinguish "
            + "assumptions from proven bugs. Return prose only. Use Persian unless another language is requested."),
    CHAT("Chat / Ask AI", "Answer the user’s question. Do not propose an automatic editor replacement.");

    private final String label;
    private final String task;

    ImprovementMode(String label, String task) {
        this.label = label;
        this.task = task;
    }

    @Override
    public String toString() {
        return label;
    }

    boolean changesCode() { return this != REVIEW && this != CHAT; }

    boolean requiresCode() { return this != CHAT; }

    String instruction(String custom, SelectionTarget target) {
        if (this == CHAT) return custom;
        StringBuilder prompt = new StringBuilder("Improvement mode: ").append(label).append("\n").append(task);
        prompt.append("\nPreserve business rules, public interfaces, logging, service contracts and output types. "
                + "Never invent defaults for missing data or silently change thresholds, rounding or error handling.");
        if (!custom.isEmpty()) {
            prompt.append("\nUser instruction within this mode: ").append(custom);
        }
        if (this == REVIEW) {
            return prompt.toString();
        }
        if (target == null) {
            return prompt.append("\nReturn only the complete revised input as plain code for manual review. "
                    + "Omit Markdown fences.").toString();
        }
        switch (target.scope) {
            case FILE:
                prompt.append("\nReturn the complete file including unchanged sections.");
                break;
            case SCRIPT:
                prompt.append("\nReturn the complete script without surrounding XML.");
                break;
            case SELECTION:
                prompt.append("\nRewrite only the selected fragment. Preserve its surrounding scope and indentation.");
                break;
        }
        return prompt.append("\nReturn a JSON object with exactly one string field named replacement. "
                + "Include the complete replacement text. Omit explanations and Markdown.").toString();
    }

    boolean whitespaceOnly(String original, String result) {
        return this == SMART && original.replaceAll("\\s+", "").equals(result.replaceAll("\\s+", ""));
    }
}
