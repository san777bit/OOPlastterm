package signalmaze.view;

import signalmaze.model.Dialogue;
import signalmaze.model.DialogueLine;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.List;

/**
 * Story dialogue box with a typewriter effect.
 * Space / Enter / E: show the whole line, then go to the next one. Esc: skip.
 */
public class DialogueDialog extends JDialog {

    private static final double CHARS_PER_SECOND = 45.0;

    private final List<DialogueLine> lines;
    private final JLabel speakerLabel = Theme.label(" ", Theme.BODY_BOLD, Theme.VIA);
    private final JTextArea textArea = new JTextArea(3, 46);
    private final Timer typewriter;
    private int index = -1;
    private String fullText = "";
    private int shownChars;
    private long lineStart;

    public DialogueDialog(Window owner, Dialogue dialogue) {
        super(owner, "Transmission", ModalityType.APPLICATION_MODAL);
        this.lines = dialogue.lines();
        setUndecorated(true);

        textArea.setEditable(false);
        textArea.setFocusable(false);
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(true);
        textArea.setOpaque(false);
        textArea.setFont(Theme.BODY);
        textArea.setForeground(Theme.TEXT);

        NeonButton next = new NeonButton("Next");
        next.addActionListener(e -> advance());
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.add(Theme.label("Space / Enter - continue    Esc - skip", Theme.SMALL, Theme.TEXT_DIM),
                BorderLayout.WEST);
        south.add(next, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setBackground(Theme.PANEL);
        content.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.TRACE_A, 2),
                BorderFactory.createEmptyBorder(14, 18, 14, 18)));
        content.add(speakerLabel, BorderLayout.NORTH);
        content.add(textArea, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        setContentPane(content);

        bindKey(KeyEvent.VK_SPACE, "advance", this::advance);
        bindKey(KeyEvent.VK_ENTER, "advance", this::advance);
        bindKey(KeyEvent.VK_E, "advance", this::advance);
        bindKey(KeyEvent.VK_ESCAPE, "skip", this::finish);

        typewriter = new Timer(15, e -> type());
        nextLine();
        pack();
        if (owner != null) {
            setLocation(owner.getX() + (owner.getWidth() - getWidth()) / 2,
                    owner.getY() + owner.getHeight() - getHeight() - 60);
        }
    }

    private void bindKey(int key, String name, Runnable action) {
        content().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, 0), name);
        content().getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private JComponent content() {
        return (JComponent) getContentPane();
    }

    private void nextLine() {
        index++;
        if (index >= lines.size()) {
            finish();
            return;
        }
        DialogueLine line = lines.get(index);
        speakerLabel.setText(line.speaker().isEmpty() ? " " : line.speaker());
        fullText = line.text();
        shownChars = 0;
        textArea.setText("");
        lineStart = System.nanoTime();
        typewriter.start();
    }

    private void type() {
        double seconds = (System.nanoTime() - lineStart) / 1e9;
        int count = Math.min(fullText.length(), (int) (seconds * CHARS_PER_SECOND));
        if (count != shownChars) {
            shownChars = count;
            textArea.setText(fullText.substring(0, count));
        }
        if (count >= fullText.length()) {
            typewriter.stop();
        }
    }

    private void advance() {
        if (shownChars < fullText.length()) {
            typewriter.stop();
            shownChars = fullText.length();
            textArea.setText(fullText);
        } else {
            nextLine();
        }
    }

    private void finish() {
        typewriter.stop();
        dispose();
    }

    /** Shows the dialogue and blocks until the player finishes or skips it. */
    public void play() {
        setVisible(true);
    }
}
