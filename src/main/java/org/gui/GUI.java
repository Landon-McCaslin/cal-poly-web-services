package gui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;

public class GUI extends JFrame {

    private static final Color BACKGROUND = new Color(18, 18, 22);
    private static final Color SIDEBAR = new Color(24, 24, 30);
    private static final Color PANEL = new Color(30, 30, 36);
    private static final Color ACCENT = new Color(99, 102, 241);
    private static final Color ACCENT_HOVER = new Color(129, 140, 248);
    private static final Color TEXT = new Color(244, 244, 245);
    private static final Color MUTED = new Color(161, 161, 170);
    private static final Color BORDER = new Color(63, 63, 70);

    private final Switchboard switchboard = new Switchboard();
    private final CardLayout contentLayout = new CardLayout();
    private final JPanel contentCards = new JPanel(contentLayout);
    private final JLabel statusLabel = new JLabel("Offline", SwingConstants.LEFT);

    public GUI() {
        setTitle("Cal Poly Web Services");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1100, 700);
        setMinimumSize(new Dimension(900, 600));
        setLocationRelativeTo(null);
        setResizable(true);
        getContentPane().setBackground(BACKGROUND);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BACKGROUND);
        root.setBorder(new EmptyBorder(12, 12, 12, 12));

        root.add(createSidebar(), BorderLayout.WEST);
        root.add(createMainArea(), BorderLayout.CENTER);
        setContentPane(root);

        showCard("server");
        setVisible(true);
    }

    private JPanel createSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(230, 0));
        sidebar.setBackground(SIDEBAR);
        sidebar.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 1, 1, 0, BORDER),
            new EmptyBorder(18, 14, 14, 14)
        ));

        JPanel brand = new JPanel(new BorderLayout());
        brand.setOpaque(false);
        brand.setBorder(new EmptyBorder(0, 6, 18, 6));

        JLabel title = new JLabel("CP Web Services");
        title.setForeground(TEXT);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));

        JLabel subtitle = new JLabel("Control workspace");
        subtitle.setForeground(MUTED);
        subtitle.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));

        brand.add(title, BorderLayout.NORTH);
        brand.add(subtitle, BorderLayout.SOUTH);
        sidebar.add(brand, BorderLayout.NORTH);

        JPanel navigation = new JPanel(new GridLayout(4, 1, 0, 8));
        navigation.setOpaque(false);

        JButton serverButton = createNavButton("Server", "Manage connection and credentials");
        JButton filesButton = createNavButton("Files", "Upload and download files");
        JButton lambdaButton = createNavButton("Lambda", "Write and run JavaScript");
        JButton historyButton = createNavButton("History", "Review transfer activity");

        serverButton.addActionListener(e -> showCard("server"));
        filesButton.addActionListener(e -> showCard("files"));
        lambdaButton.addActionListener(e -> showCard("lambda"));
        historyButton.addActionListener(e -> showCard("history"));

        navigation.add(serverButton);
        navigation.add(filesButton);
        navigation.add(lambdaButton);
        navigation.add(historyButton);

        sidebar.add(navigation, BorderLayout.CENTER);

        JPanel status = new JPanel(new BorderLayout());
        status.setOpaque(false);
        status.setBorder(new EmptyBorder(14, 6, 2, 6));

        JSeparator separator = new JSeparator();
        separator.setForeground(BORDER);

        JPanel statusRow = new JPanel(new BorderLayout());
        statusRow.setOpaque(false);
        statusRow.setBorder(new EmptyBorder(12, 0, 0, 0));

        JLabel statusDot = new JLabel("●");
        statusDot.setForeground(MUTED);
        statusDot.setBorder(new EmptyBorder(0, 0, 0, 7));

        statusLabel.setForeground(MUTED);
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));

        statusRow.add(statusDot, BorderLayout.WEST);
        statusRow.add(statusLabel, BorderLayout.CENTER);
        status.add(separator, BorderLayout.NORTH);
        status.add(statusRow, BorderLayout.CENTER);
        sidebar.add(status, BorderLayout.SOUTH);

        return sidebar;
    }

    private JButton createNavButton(String title, String description) {
        JButton button = new JButton("<html><b>" + title + "</b><br><font size='-1' color='#a1a1aa'>"
            + description + "</font></html>");
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setForeground(TEXT);
        button.setBackground(PANEL);
        button.setOpaque(true);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setContentAreaFilled(false);
        button.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        button.setPreferredSize(new Dimension(200, 58));
        button.setBorder(new EmptyBorder(10, 12, 10, 12));
        button.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));

        button.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseEntered(java.awt.event.MouseEvent event) {
                button.setContentAreaFilled(true);
                button.setBackground(PANEL);
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent event) {
                button.setContentAreaFilled(false);
            }
        });

        return button;
    }

    private JPanel createMainArea() {
        JPanel mainArea = new JPanel(new BorderLayout());
        mainArea.setBackground(BACKGROUND);
        mainArea.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 1, BORDER));

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(SIDEBAR);
        header.setBorder(new EmptyBorder(14, 22, 14, 22));

        JLabel headerTitle = new JLabel("Workspace");
        headerTitle.setForeground(TEXT);
        headerTitle.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        header.add(headerTitle, BorderLayout.WEST);

        JLabel connectionBadge = new JLabel("  DISCONNECTED  ");
        connectionBadge.setOpaque(true);
        connectionBadge.setBackground(new Color(63, 63, 70));
        connectionBadge.setForeground(MUTED);
        connectionBadge.setFont(new Font(Font.MONOSPACED, Font.BOLD, 11));
        connectionBadge.setBorder(new EmptyBorder(6, 8, 6, 8));
        header.add(connectionBadge, BorderLayout.EAST);
        mainArea.add(header, BorderLayout.NORTH);

        contentCards.setOpaque(false);
        contentCards.setBorder(new EmptyBorder(22, 22, 22, 22));
        contentCards.add(createServerPanel(), "server");
        contentCards.add(createFilesPanel(), "files");
        contentCards.add(createLambdaPanel(), "lambda");
        contentCards.add(createHistoryPanel(), "history");
        mainArea.add(contentCards, BorderLayout.CENTER);

        return mainArea;
    }

    private JPanel createServerPanel() {
        JPanel panel = createCardPanel("Server connection", "Connect to a CPWS server and manage session credentials.");
        panel.add(createPlaceholder("Connection controls", "Server host, port, HTTPS, and bearer token settings will appear here."),
            createPlaceholderConstraints(0));
        panel.add(createPlaceholder("Session status", "Connection and authentication status will appear here."),
            createPlaceholderConstraints(1));
        return panel;
    }

    private JPanel createFilesPanel() {
        JPanel panel = createCardPanel("File workspace", "Browse, upload, download, and organize remote files.");
        panel.add(createPlaceholder("Remote files", "The server file browser and folder navigation will appear here."),
            createPlaceholderConstraints(0));
        panel.add(createPlaceholder("Transfer queue", "Upload and download progress will appear here."),
            createPlaceholderConstraints(1));
        return panel;
    }

    private JPanel createLambdaPanel() {
        JPanel panel = createCardPanel("Lambda editor", "Write JavaScript and view execution output.");
        panel.add(createPlaceholder("Source", "The JavaScript editor and Run control will appear here."),
            createPlaceholderConstraints(0));
        panel.add(createPlaceholder("Console", "Lambda stdout, stderr, and result codes will appear here."),
            createPlaceholderConstraints(1));
        return panel;
    }

    private JPanel createHistoryPanel() {
        JPanel panel = createCardPanel("Activity history", "Review file transfers and server access activity.");
        panel.add(createPlaceholder("Activity", "Upload and download records will appear here."),
            createPlaceholderConstraints(0));
        return panel;
    }

    private JPanel createCardPanel(String title, String description) {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setOpaque(false);

        GridBagConstraints titleConstraints = new GridBagConstraints();
        titleConstraints.gridx = 0;
        titleConstraints.gridy = 0;
        titleConstraints.gridwidth = 2;
        titleConstraints.weightx = 1;
        titleConstraints.fill = GridBagConstraints.HORIZONTAL;
        titleConstraints.insets = new Insets(0, 0, 18, 0);

        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);

        JLabel headingTitle = new JLabel(title);
        headingTitle.setForeground(TEXT);
        headingTitle.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));

        JLabel headingDescription = new JLabel(description);
        headingDescription.setForeground(MUTED);
        headingDescription.setBorder(new EmptyBorder(6, 0, 0, 0));

        heading.add(headingTitle, BorderLayout.NORTH);
        heading.add(headingDescription, BorderLayout.SOUTH);
        panel.add(heading, titleConstraints);
        return panel;
    }

    private JPanel createPlaceholder(String title, String text) {
        JPanel placeholder = new JPanel(new BorderLayout());
        placeholder.setBackground(PANEL);
        placeholder.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER),
            new EmptyBorder(16, 16, 16, 16)
        ));

        JLabel label = new JLabel(title);
        label.setForeground(TEXT);
        label.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));

        JTextArea description = new JTextArea(text);
        description.setEditable(false);
        description.setFocusable(false);
        description.setOpaque(false);
        description.setForeground(MUTED);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.setBorder(new EmptyBorder(10, 0, 0, 0));

        placeholder.add(label, BorderLayout.NORTH);
        placeholder.add(description, BorderLayout.CENTER);
        return placeholder;
    }

    private GridBagConstraints createPlaceholderConstraints(int column) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = column;
        constraints.gridy = 1;
        constraints.weightx = 1;
        constraints.weighty = 1;
        constraints.fill = GridBagConstraints.BOTH;
        constraints.insets = new Insets(0, column == 0 ? 0 : 8, 0, column == 1 ? 0 : 8);
        return constraints;
    }

    private void showCard(String name) {
        contentLayout.show(contentCards, name);
    }

    public void setConnectionStatus(boolean connected, String server) {
        statusLabel.setText(connected ? "Connected to " + server : "Offline");
        statusLabel.setForeground(connected ? new Color(74, 222, 128) : MUTED);
    }

    public Switchboard getSwitchboard() {
        return switchboard;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(GUI::new);
    }
}
