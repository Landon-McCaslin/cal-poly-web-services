package org.gui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * Composes the application window, navigation, tab panels, and shared services.
 *
 * Updated by Landon McCaslin to show the assistant window before displaying the main window.
 *
 * @author Marshall Ramsey
 * @version 1.0.1
 */
public class GUI extends JFrame {
    private final Switchboard switchboard = new Switchboard();
    private final CardLayout contentLayout = new CardLayout();
    private final JPanel contentCards = new JPanel(contentLayout);
    private final JLabel statusLabel = new JLabel("Offline", SwingConstants.LEFT);
    private final JLabel connectionBadge = new JLabel("  DISCONNECTED  ");
    private final JButton assistantButton = new JButton("AI assistant");
    private final TransferHistory transferHistory = new TransferHistory();
    private ServerPanel serverPanel;
    private FileWorkspacePanel fileWorkspacePanel;
    private AssistantWindow assistantWindow;

    public GUI() {
        setTitle("Cal Poly Web Services");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1100, 700);
        setMinimumSize(new Dimension(900, 600));
        setLocationRelativeTo(null);
        setResizable(true);
        getContentPane().setBackground(GuiSupport.BACKGROUND);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(GuiSupport.BACKGROUND);
        root.setBorder(new EmptyBorder(12, 12, 12, 12));
        root.add(createSidebar(), BorderLayout.WEST);
        root.add(createMainArea(), BorderLayout.CENTER);
        setContentPane(root);

        switchboard.addConnectionListener(this::setConnectionStatus);
        assistantWindow = new AssistantWindow(this, switchboard, serverPanel,
            fileWorkspacePanel, transferHistory);
        assistantButton.addActionListener(event -> assistantWindow.toggle());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                assistantWindow.shutdown();
            }
        });
        assistantWindow.showWindow();
        setVisible(true);
    }

    private JPanel createSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(230, 0));
        sidebar.setBackground(GuiSupport.SIDEBAR);
        sidebar.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 1, 1, 0, GuiSupport.BORDER),
            new EmptyBorder(18, 14, 14, 14)
        ));

        JPanel brand = new JPanel(new BorderLayout());
        brand.setOpaque(false);
        brand.setBorder(new EmptyBorder(0, 6, 18, 6));
        JLabel title = new JLabel("CP Web Services");
        title.setForeground(GuiSupport.TEXT);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        JLabel subtitle = new JLabel("Control workspace");
        subtitle.setForeground(GuiSupport.MUTED);
        subtitle.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        brand.add(title, BorderLayout.NORTH);
        brand.add(subtitle, BorderLayout.SOUTH);
        sidebar.add(brand, BorderLayout.NORTH);

        JPanel navigation = new JPanel(new GridLayout(4, 1, 0, 8));
        navigation.setOpaque(false);
        addNavigationButton(navigation, "Server", "Manage connection and credentials", "server");
        addNavigationButton(navigation, "Files", "Upload and download files", "files");
        addNavigationButton(navigation, "Lambda", "Write and run JavaScript", "lambda");
        addNavigationButton(navigation, "History", "Review transfer activity", "history");
        sidebar.add(navigation, BorderLayout.CENTER);

        JPanel status = new JPanel(new BorderLayout());
        status.setOpaque(false);
        status.setBorder(new EmptyBorder(14, 6, 2, 6));
        JSeparator separator = new JSeparator();
        separator.setForeground(GuiSupport.BORDER);
        JPanel statusRow = new JPanel(new BorderLayout());
        statusRow.setOpaque(false);
        statusRow.setBorder(new EmptyBorder(12, 0, 0, 0));
        JLabel statusDot = new JLabel("●");
        statusDot.setForeground(GuiSupport.MUTED);
        statusDot.setBorder(new EmptyBorder(0, 0, 0, 7));
        statusLabel.setForeground(GuiSupport.MUTED);
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        statusRow.add(statusDot, BorderLayout.WEST);
        statusRow.add(statusLabel, BorderLayout.CENTER);
        status.add(separator, BorderLayout.NORTH);
        status.add(statusRow, BorderLayout.CENTER);
        sidebar.add(status, BorderLayout.SOUTH);
        return sidebar;
    }

    private void addNavigationButton(JPanel navigation, String title, String description, String card) {
        JButton button = new JButton("<html><b>" + title + "</b><br><font size='-1' color='#a1a1aa'>"
            + description + "</font></html>");
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setForeground(GuiSupport.TEXT);
        button.setBackground(GuiSupport.PANEL);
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
                button.setBackground(GuiSupport.PANEL);
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent event) {
                button.setContentAreaFilled(false);
            }
        });
        button.addActionListener(event -> showCard(card));
        navigation.add(button);
    }

    private JPanel createMainArea() {
        JPanel mainArea = new JPanel(new BorderLayout());
        mainArea.setBackground(GuiSupport.BACKGROUND);
        mainArea.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 1, GuiSupport.BORDER));

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(GuiSupport.SIDEBAR);
        header.setBorder(new EmptyBorder(14, 22, 14, 22));
        JLabel headerTitle = new JLabel("Workspace");
        headerTitle.setForeground(GuiSupport.TEXT);
        headerTitle.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        header.add(headerTitle, BorderLayout.WEST);

        connectionBadge.setOpaque(true);
        connectionBadge.setBackground(new Color(63, 63, 70));
        connectionBadge.setForeground(GuiSupport.MUTED);
        connectionBadge.setFont(new Font(Font.MONOSPACED, Font.BOLD, 11));
        connectionBadge.setBorder(new EmptyBorder(6, 8, 6, 8));
        assistantButton.setBackground(GuiSupport.PANEL);
        assistantButton.setForeground(GuiSupport.TEXT);
        assistantButton.setFocusPainted(false);
        assistantButton.setBorder(new EmptyBorder(7, 12, 7, 12));
        JPanel headerActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        headerActions.setOpaque(false);
        headerActions.add(assistantButton);
        headerActions.add(connectionBadge);
        header.add(headerActions, BorderLayout.EAST);
        mainArea.add(header, BorderLayout.NORTH);

        contentCards.setOpaque(false);
        contentCards.setBorder(new EmptyBorder(22, 22, 22, 22));
        serverPanel = new ServerPanel(switchboard);
        contentCards.add(serverPanel, "server");
        fileWorkspacePanel = new FileWorkspacePanel(switchboard, transferHistory);
        contentCards.add(fileWorkspacePanel, "files");
        contentCards.add(new LambdaPanel(switchboard), "lambda");
        contentCards.add(new HistoryPanel(switchboard, transferHistory), "history");
        mainArea.add(contentCards, BorderLayout.CENTER);
        return mainArea;
    }

    private void showCard(String name) {
        contentLayout.show(contentCards, name);
    }

    public void setConnectionStatus(boolean connected, String server) {
        Runnable update = () -> {
            statusLabel.setText(connected ? "Connected to " + server : "Offline");
            statusLabel.setForeground(connected ? GuiSupport.SUCCESS : GuiSupport.MUTED);
            connectionBadge.setText(connected ? "  CONNECTED  " : "  DISCONNECTED  ");
            connectionBadge.setBackground(connected ? GuiSupport.SUCCESS : new Color(63, 63, 70));
            connectionBadge.setForeground(connected ? GuiSupport.BACKGROUND : GuiSupport.MUTED);
        };
        if (SwingUtilities.isEventDispatchThread()) {
            update.run();
        } else {
            SwingUtilities.invokeLater(update);
        }
    }

    public Switchboard getSwitchboard() {
        return switchboard;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(GUI::new);
    }
}
