package signalmaze.view;

import signalmaze.exceptions.InvalidPlayerNameException;
import signalmaze.model.DifficultyStrategy;
import signalmaze.model.PlayerName;
import signalmaze.model.Settings;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;

/** Modal dialog for the player name, difficulty and story-dialogue option. */
public class SettingsDialog extends JDialog {

    private final Settings settings;
    private final JTextField nameField = new JTextField(16);
    private final JComboBox<DifficultyStrategy> difficultyBox =
            new JComboBox<>(DifficultyStrategy.all().toArray(new DifficultyStrategy[0]));
    private final JCheckBox dialoguesBox = new JCheckBox("Show story dialogues");
    private final JLabel errorLabel = new JLabel(" ");
    private boolean saved;

    public SettingsDialog(Window owner, Settings settings) {
        super(owner, "Settings", ModalityType.APPLICATION_MODAL);
        this.settings = settings;

        nameField.setText(settings.getPlayerName());
        for (int i = 0; i < difficultyBox.getItemCount(); i++) {
            if (difficultyBox.getItemAt(i).getName().equals(settings.getDifficultyName())) {
                difficultyBox.setSelectedIndex(i);
            }
        }
        dialoguesBox.setSelected(settings.isShowDialogues());
        errorLabel.setForeground(new Color(0xC0392B));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(16, 16, 8, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        addRow(form, c, 0, "Player name (max " + PlayerName.MAX_LENGTH + "):", nameField);
        addRow(form, c, 1, "Difficulty:", difficultyBox);
        c.gridx = 1;
        c.gridy = 2;
        form.add(dialoguesBox, c);
        c.gridy = 3;
        form.add(new JLabel("Difficulty applies to the next new game."), c);
        c.gridx = 0;
        c.gridy = 4;
        c.gridwidth = 2;
        form.add(errorLabel, c);

        JButton save = new JButton("Save");
        JButton cancel = new JButton("Cancel");
        save.addActionListener(e -> onSave());
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(save);
        buttons.add(cancel);

        getContentPane().add(form, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(save);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
        getRootPane().getActionMap().put("close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    private static void addRow(JPanel form, GridBagConstraints c, int row, String label, JComponent field) {
        c.gridx = 0;
        c.gridy = row;
        form.add(new JLabel(label), c);
        c.gridx = 1;
        form.add(field, c);
    }

    private void onSave() {
        try {
            settings.setPlayerName(nameField.getText()); // validates, may throw
        } catch (InvalidPlayerNameException ex) {
            errorLabel.setText(ex.getMessage());
            nameField.requestFocusInWindow();
            nameField.selectAll();
            return;
        }
        DifficultyStrategy difficulty = (DifficultyStrategy) difficultyBox.getSelectedItem();
        if (difficulty != null) {
            settings.setDifficultyName(difficulty.getName());
        }
        settings.setShowDialogues(dialoguesBox.isSelected());
        saved = true;
        dispose();
    }

    /** Shows the dialog and blocks until it is closed. @return true if the user saved */
    public boolean showDialog() {
        setVisible(true);
        return saved;
    }
}
