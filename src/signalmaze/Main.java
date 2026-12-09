package signalmaze;

import signalmaze.controller.AppController;
import signalmaze.util.AppLog;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.nio.file.Paths;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Entry point of Signal Maze. */
public final class Main {

    private static final Logger LOG = AppLog.get(Main.class);

    private Main() {
    }

    public static void main(String[] args) {
        AppLog.init(Paths.get("data", "signalmaze.log"));

        // Last line of defence: an unexpected bug is logged and shown, the window stays open.
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            LOG.log(Level.SEVERE, "Uncaught exception in " + thread.getName(), error);
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,
                    "Something went wrong: " + error + "\nDetails are in data/signalmaze.log",
                    "Unexpected error", JOptionPane.ERROR_MESSAGE));
        });

        // Swing must be created and used only on the Event Dispatch Thread.
        SwingUtilities.invokeLater(() -> new AppController().start());
    }
}
