package signalmaze.model;

import signalmaze.exceptions.InvalidPlayerNameException;

/** User preferences, stored in data/settings.properties. */
public class Settings {

    public static final String DEFAULT_NAME = "Player";

    private String playerName = DEFAULT_NAME;
    private String difficultyName = new NormalDifficulty().getName();
    private boolean showDialogues = true;
    /** Folder of the (possibly shared) leaderboard; empty means the default data folder. */
    private String leaderboardFolder = "";

    public String getLeaderboardFolder() {
        return leaderboardFolder;
    }

    public void setLeaderboardFolder(String folder) {
        this.leaderboardFolder = folder == null ? "" : folder.trim();
    }

    public String getPlayerName() {
        return playerName;
    }

    /** Encapsulation: the field can only hold a valid name. */
    public void setPlayerName(String name) throws InvalidPlayerNameException {
        this.playerName = PlayerName.validate(name);
    }

    public String getDifficultyName() {
        return difficultyName;
    }

    /** Unknown names fall back to Normal. */
    public void setDifficultyName(String name) {
        this.difficultyName = DifficultyStrategy.byName(name).getName();
    }

    public DifficultyStrategy getDifficulty() {
        return DifficultyStrategy.byName(difficultyName);
    }

    public boolean isShowDialogues() {
        return showDialogues;
    }

    public void setShowDialogues(boolean showDialogues) {
        this.showDialogues = showDialogues;
    }
}
