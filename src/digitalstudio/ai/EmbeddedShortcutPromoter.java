package digitalstudio.ai;

import com.intellij.openapi.actionSystem.ActionPromoter;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.DataContext;

import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.util.Collections;
import java.util.List;

public final class EmbeddedShortcutPromoter implements ActionPromoter {
    @Override
    public List<AnAction> promote(List<AnAction> actions, DataContext context) {
        for (AnAction action : actions) {
            if (action instanceof SuggestImprovementAction) {
                Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
                if (EditorContext.embedded(EditorContext.at(focus, CommonDataKeys.EDITOR.getData(context)))) {
                    return Collections.singletonList(action);
                }
            }
        }
        return Collections.emptyList();
    }
}
