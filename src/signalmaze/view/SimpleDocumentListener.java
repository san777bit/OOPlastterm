package signalmaze.view;

import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * DocumentListener has three methods; this functional interface reduces it to one,
 * so it can be written as a lambda: {@code field.getDocument().addDocumentListener((SimpleDocumentListener) e -> ...)}.
 */
@FunctionalInterface
public interface SimpleDocumentListener extends DocumentListener {

    void changed(DocumentEvent e);

    @Override
    default void insertUpdate(DocumentEvent e) {
        changed(e);
    }

    @Override
    default void removeUpdate(DocumentEvent e) {
        changed(e);
    }

    @Override
    default void changedUpdate(DocumentEvent e) {
        changed(e);
    }
}
