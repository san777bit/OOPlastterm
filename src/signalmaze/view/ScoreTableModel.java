package signalmaze.view;

import signalmaze.model.Leaderboard;
import signalmaze.model.ScoreEntry;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;

/** Adapts a list of {@link ScoreEntry} to the JTable API. */
public class ScoreTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Rank", "Player", "Level", "Difficulty", "Date"};

    private List<ScoreEntry> rows = new ArrayList<>();
    private Leaderboard leaderboard = new Leaderboard();

    public void setRows(List<ScoreEntry> rows, Leaderboard leaderboard) {
        this.rows = List.copyOf(rows);
        this.leaderboard = leaderboard;
        fireTableDataChanged();
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        return column == 0 || column == 2 ? Integer.class : String.class;
    }

    @Override
    public Object getValueAt(int row, int column) {
        ScoreEntry e = rows.get(row);
        return switch (column) {
            case 0 -> leaderboard.rankOf(e);
            case 1 -> e.playerName();
            case 2 -> e.level();
            case 3 -> e.difficulty();
            case 4 -> e.date().toString();
            default -> throw new IndexOutOfBoundsException("No column " + column);
        };
    }
}
