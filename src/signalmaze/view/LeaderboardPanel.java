package signalmaze.view;

import signalmaze.model.Leaderboard;
import signalmaze.model.ScoreEntry;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.JTableHeader;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.Timer;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Leaderboard screen: searchable, sortable JTable plus export/import buttons. */
public class LeaderboardPanel extends JPanel {

    // LinkedHashMap: keeps insertion order, so the combo box shows options in this order.
    private static final Map<String, Comparator<ScoreEntry>> SORT_OPTIONS = new LinkedHashMap<>();

    static {
        SORT_OPTIONS.put("Best level", ScoreEntry.BY_LEVEL);
        SORT_OPTIONS.put("Player name", ScoreEntry.BY_NAME);
        SORT_OPTIONS.put("Newest first", ScoreEntry.BY_DATE);
    }

    private final ScoreTableModel tableModel = new ScoreTableModel();
    private final JTextField searchField = new JTextField(14);
    private final JComboBox<String> sortBox = new JComboBox<>(SORT_OPTIONS.keySet().toArray(new String[0]));
    private final JLabel summaryLabel = Theme.label(" ", Theme.SMALL, Theme.TEXT_DIM);
    private final JLabel liveLabel = Theme.label(" ", Theme.SMALL, Theme.TEXT_DIM);
    private final Timer newsReset = new Timer(6000, e -> refresh());
    private Leaderboard leaderboard = new Leaderboard();

    public LeaderboardPanel(AppActions actions) {
        super(new BorderLayout(0, 10));
        setBackground(Theme.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(20, 40, 20, 40));

        JLabel title = Theme.label("LEADERBOARD", Theme.HEADING, Theme.TRACE_A);
        JPanel titleBox = new JPanel(new GridLayout(0, 1));
        titleBox.setOpaque(false);
        titleBox.add(title);
        titleBox.add(liveLabel);
        newsReset.setRepeats(false);
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        filters.setOpaque(false);
        filters.add(Theme.label("Search:", Theme.BODY, Theme.TEXT));
        filters.add(searchField);
        filters.add(Theme.label("Sort:", Theme.BODY, Theme.TEXT));
        filters.add(sortBox);
        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(titleBox, BorderLayout.WEST);
        north.add(filters, BorderLayout.EAST);

        JTable table = new JTable(tableModel);
        table.setFont(Theme.BODY);
        table.setRowHeight(26);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setBackground(Theme.PANEL);
        table.setForeground(Theme.TEXT);
        table.setGridColor(Theme.withAlpha(Theme.TRACE_A, 0.2));
        table.setSelectionBackground(Theme.scale(Theme.TRACE_A, 0.35));
        table.setSelectionForeground(Theme.TEXT);
        JTableHeader header = table.getTableHeader();
        header.setFont(Theme.BODY_BOLD);
        header.setReorderingAllowed(false);
        JScrollPane scroll = new JScrollPane(table);
        scroll.getViewport().setBackground(Theme.PANEL);
        scroll.setPreferredSize(new Dimension(700, 400));

        NeonButton back = new NeonButton("Back");
        NeonButton export = new NeonButton("Export CSV...", Theme.TRACE_B);
        NeonButton importButton = new NeonButton("Import CSV...", Theme.TRACE_B);
        back.addActionListener(e -> actions.showMainMenu());
        export.addActionListener(e -> actions.exportScores());
        importButton.addActionListener(e -> actions.importScores());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        buttons.setOpaque(false);
        buttons.add(export);
        buttons.add(importButton);
        buttons.add(back);
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.add(summaryLabel, BorderLayout.WEST);
        south.add(buttons, BorderLayout.EAST);

        add(north, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        searchField.getDocument().addDocumentListener((SimpleDocumentListener) e -> refresh());
        sortBox.addActionListener(e -> refresh());
    }

    public void setLeaderboard(Leaderboard leaderboard) {
        this.leaderboard = leaderboard;
        refresh();
    }

    /** Shows where the live data comes from, e.g. "LIVE  shared: D:\OneDrive\SignalMaze". */
    public void setLiveSource(String text) {
        liveLabel.setText("\u25CF " + text);
        liveLabel.setForeground(Theme.TRACE_A);
    }

    /** Highlights a message about scores that just arrived from another player. */
    public void showNews(String message) {
        summaryLabel.setText(message);
        summaryLabel.setForeground(Theme.VIA);
        newsReset.restart();
    }

    public void refresh() {
        summaryLabel.setForeground(Theme.TEXT_DIM);
        Comparator<ScoreEntry> order = SORT_OPTIONS.getOrDefault(
                (String) sortBox.getSelectedItem(), ScoreEntry.BY_LEVEL);
        List<ScoreEntry> rows = leaderboard.query(searchField.getText(), order);
        tableModel.setRows(rows, leaderboard);
        summaryLabel.setText(rows.size() + " of " + leaderboard.size() + " scores   |   players: "
                + leaderboard.bestLevelByPlayer().size());
    }
}
