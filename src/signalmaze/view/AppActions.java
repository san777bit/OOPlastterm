package signalmaze.view;

/**
 * Everything the user can ask the application to do from menus and buttons.
 * Views call these methods; the controller implements them. This keeps the
 * views free of application logic (MVC).
 */
public interface AppActions {

    void newGame();

    void continueGame();

    void saveGame();

    void loadGame();

    void togglePause();

    void showMainMenu();

    void showLeaderboard();

    void openSettings();

    void exportScores();

    void importScores();

    void chooseLeaderboardFolder();

    void configureCloud();

    void showHelp();

    void showAbout();

    void quit();
}
