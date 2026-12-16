package org.gui;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

/**
 * Shared styling and page-layout helpers for GUI panels.
 *
 * @author Marshall Ramsey
 * @version 1.0.0
 */
final class GuiSupport {
    static final Color BACKGROUND = new Color(18, 18, 22);
    static final Color SIDEBAR = new Color(24, 24, 30);
    static final Color PANEL = new Color(30, 30, 36);
    static final Color TEXT = new Color(244, 244, 245);
    static final Color MUTED = new Color(161, 161, 170);
    static final Color BORDER = new Color(63, 63, 70);
    static final Color SUCCESS = new Color(74, 222, 128);
    static final Color ERROR = new Color(248, 113, 113);

    private GuiSupport() {
    }

    static JPanel createPage(String title, String description) {
        JPanel page = new JPanel(new GridBagLayout());
        page.setOpaque(false);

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

        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.gridy = 0;
        constraints.gridwidth = 2;
        constraints.weightx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.insets = new Insets(0, 0, 18, 0);
        page.add(heading, constraints);
        return page;
    }

    static void addPageContent(JPanel page, Component content) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.gridy = 1;
        constraints.gridwidth = 2;
        constraints.weightx = 1;
        constraints.weighty = 1;
        constraints.fill = GridBagConstraints.BOTH;
        page.add(content, constraints);
    }

    static void styleInput(JTextField field) {
        field.setBackground(PANEL);
        field.setForeground(TEXT);
        field.setCaretColor(TEXT);
        field.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER),
            new EmptyBorder(8, 10, 8, 10)
        ));
    }
}