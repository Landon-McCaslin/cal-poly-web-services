package gui;
import javax.swing.*;
import javax.swing.border.*;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.Font;
import java.awt.BorderLayout;


public class GUI extends JFrame implements ActionListener {

    Switchboard swithcboard = new Switchboard();

    // ------ MISC
    Font DEFAULT_FONT = new Font("Roboto Mono", Font.PLAIN, 16);

    Color ACCENT_COLOR = Color.WHITE;
    Color BACKGROUND_COLOR = Color.BLACK;
    Color BAD_COLOR = Color.RED;
    Color GOOD_COLOR = Color.GREEN;

    Border DEFAULT_BORDER = BorderFactory.createLineBorder(ACCENT_COLOR);
    //


    // ------ MENU BAR
    Dimension MENU_BAR_SIZE = new Dimension(500, 100);
    JMenuBar menuBar;

    JMenu fileMenu;
    JMenuItem uploadItem;
    JMenuItem downloadItem;
    JMenuItem uploadHistoryItem;
    JMenuItem accessHistoryItem;

    JMenu serverMenu;
    JMenuItem connectItem;
    JMenuItem disconnectItem;

    JMenu lambdaMenu;
    JMenuItem runItem;
    // ---------

    // ------ TITLE PANEL
    Font TITLE_FONT = new Font("Roboto Mono", Font.ITALIC, 30);
    Dimension TITLE_PANEL_SIZE = new Dimension(400, 50);

    JPanel titlePanel;
    // --------


    
    public GUI(){

        setUpBackground(this);
        setUpTitlePanel(this);
        setUpMenuBar(this);
        this.setVisible(true);

    }

    private void setUpBackground(JFrame frame){

        frame.setTitle("Cal Poly Web Services");
        frame.setLayout(new FlowLayout());
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setResizable(false);
        frame.setSize(1920, 1080);
        frame.getContentPane().setBackground(BACKGROUND_COLOR);



    }

    private void setUpMenuBar(JFrame frame) {

        menuBar = new JMenuBar();

        fileMenu = new JMenu("File");

        uploadItem = new JMenuItem("Upload File");
        downloadItem = new JMenuItem("Download File");
        uploadHistoryItem = new JMenuItem("View Upload History");
        accessHistoryItem = new JMenuItem("View Access History");
        fileMenu.add(uploadItem);
        fileMenu.add(downloadItem);
        fileMenu.add(uploadHistoryItem);
        fileMenu.add(accessHistoryItem);

        serverMenu = new JMenu("Server");
        connectItem = new JMenuItem("Connect to Server");
        disconnectItem = new JMenuItem("Discconect from server");
        serverMenu.add(connectItem);
        serverMenu.add(disconnectItem);

        lambdaMenu = new JMenu("Lambda");
        runItem = new JMenuItem("Run Lambda Function");
        lambdaMenu.add(runItem);

        for (JMenuItem item : new JMenuItem[] {
            uploadItem,
            downloadItem,
            uploadHistoryItem,
            accessHistoryItem,
            connectItem,
            disconnectItem,
            runItem
        }) {
            item.setForeground(ACCENT_COLOR);
            item.setBackground(BACKGROUND_COLOR);
            item.setFont(DEFAULT_FONT);
            item.addActionListener(this);
        }

        for (JMenu menu : new JMenu[] {
            fileMenu,
            serverMenu,
            lambdaMenu
        }) {
            menu.setForeground(ACCENT_COLOR);
            menu.setBackground(BACKGROUND_COLOR);
            menu.setFont(DEFAULT_FONT);
            menuBar.add(menu);
        }

        menuBar.setPreferredSize(MENU_BAR_SIZE);
        menuBar.setBackground(BACKGROUND_COLOR);
        menuBar.setForeground(ACCENT_COLOR);
        menuBar.setFont(DEFAULT_FONT);
        menuBar.setBorder(DEFAULT_BORDER);

        frame.add(menuBar);




    }

    private void setUpTitlePanel(JFrame frame) {
        titlePanel = new JPanel();

        JLabel titleLabel = new JLabel("Cal Poly Web Services", SwingConstants.CENTER);
        titleLabel.setForeground(ACCENT_COLOR);
        titleLabel.setFont(TITLE_FONT);


        titlePanel.setLayout(new BorderLayout());
        titlePanel.setPreferredSize(TITLE_PANEL_SIZE);
        titlePanel.setBackground(BACKGROUND_COLOR);
        titlePanel.setBorder(DEFAULT_BORDER);
        titlePanel.add(titleLabel, BorderLayout.CENTER);

        frame.add(titlePanel);
    }

    @Override
    public void actionPerformed(ActionEvent e) {


        switch (e.getActionCommand()) {

            case "Upload File":
                System.out.println("Uploading item");
                break;
            case "Download File":
                System.out.println("Downloading file");
                break;
            case "View Upload History":
                System.out.println("Viewing upload history");
                break;

            default:
                System.out.println("Unimplemented-- Program should not be uploading this");
        } 


    }

}
