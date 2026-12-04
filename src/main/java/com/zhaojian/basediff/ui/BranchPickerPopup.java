package com.zhaojian.basediff.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.popup.JBPopup;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.ui.ColoredListCellRenderer;
import com.intellij.ui.CollectionListModel;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.JBColor;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.event.DocumentEvent;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Rectangle;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Searchable branch dropdown used by the two selectors in the top bar.
 *
 * <p>The popup is a regular component popup, so it opens underneath the button without taking over
 * the IDE and closes by clicking elsewhere.
 */
public final class BranchPickerPopup {

    private BranchPickerPopup() {
    }

    public static void show(@NotNull Project project,
                            @NotNull JComponent anchor,
                            @NotNull String title,
                            @NotNull List<String> branches,
                            @Nullable String selected,
                            @NotNull String currentBranch,
                            @NotNull Consumer<String> onSelected) {
        List<String> ordered = new ArrayList<>();
        // Current branch first: it is the default target and the only editable one.
        if (branches.contains(currentBranch)) {
            ordered.add(currentBranch);
        }
        for (String branch : branches) {
            if (!branch.equals(currentBranch)) {
                ordered.add(branch);
            }
        }
        if (ordered.isEmpty()) {
            return;
        }

        CollectionListModel<String> model = new CollectionListModel<>();
        JBList<String> list = new JBList<>(model);
        JBTextField filter = new JBTextField();
        JBLabel status = new JBLabel();

        filter.getEmptyText().setText("输入分支名搜索…");
        status.setForeground(JBColor.GRAY);

        list.setCellRenderer(new ColoredListCellRenderer<String>() {
            @Override
            protected void customizeCellRenderer(@NotNull JList<? extends String> jList,
                                                 String value,
                                                 int index,
                                                 boolean selected,
                                                 boolean hasFocus) {
                append(value, SimpleTextAttributes.REGULAR_ATTRIBUTES);
                if (value.equals(currentBranch)) {
                    append("  当前分支", SimpleTextAttributes.GRAYED_SMALL_ATTRIBUTES);
                }
                setToolTipText(value);
            }
        });

        JBPopup[] popupHolder = new JBPopup[1];

        Runnable accept = () -> {
            String value = list.getSelectedValue();
            if (value == null && model.getSize() > 0) {
                value = model.getElementAt(0);
            }
            if (value != null && popupHolder[0] != null) {
                onSelected.accept(value);
                popupHolder[0].cancel();
            }
        };

        Runnable update = () -> {
            String query = filter.getText().trim().toLowerCase(Locale.ROOT);
            String keep = list.getSelectedValue();
            if (keep == null) {
                keep = selected;
            }
            model.removeAll();
            for (String branch : ordered) {
                if (query.isEmpty() || branch.toLowerCase(Locale.ROOT).contains(query)) {
                    model.add(branch);
                }
            }
            int index = keep == null ? -1 : indexOf(model, keep);
            if (index < 0 && model.getSize() > 0) {
                index = 0;
            }
            if (index >= 0) {
                list.setSelectedIndex(index);
            }
            String preferred = selected == null ? "" : selected;
            status.setText(model.getSize() == ordered.size()
                    ? "共 " + ordered.size() + " 个分支"
                    : "显示 " + model.getSize() + " / " + ordered.size() + " 个分支"
                            + (preferred.isEmpty() ? "" : " · 当前选择 " + preferred));
        };

        filter.getDocument().addDocumentListener(new DocumentAdapter() {
            @Override
            protected void textChanged(@NotNull DocumentEvent event) {
                update.run();
            }
        });

        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                int index = list.locationToIndex(event.getPoint());
                Rectangle bounds = index < 0 ? null : list.getCellBounds(index, index);
                if (bounds != null && bounds.contains(event.getPoint())) {
                    accept.run();
                }
            }
        });
        list.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ENTER) {
                    accept.run();
                }
            }
        });
        filter.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ENTER) {
                    accept.run();
                } else if (event.getKeyCode() == KeyEvent.VK_DOWN) {
                    list.requestFocusInWindow();
                }
            }
        });

        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        header.add(new JBLabel("搜索"), BorderLayout.WEST);
        header.add(filter, BorderLayout.CENTER);

        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBorder(JBUI.Borders.empty(10));
        content.setPreferredSize(new Dimension(JBUI.scale(560), JBUI.scale(460)));
        content.add(header, BorderLayout.NORTH);
        content.add(new JBScrollPane(list), BorderLayout.CENTER);

        JButton acceptButton = new JButton("选择");
        acceptButton.addActionListener(e -> accept.run());
        JPanel footer = new JPanel(new BorderLayout(8, 0));
        footer.setOpaque(false);
        footer.add(status, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        actions.setOpaque(false);
        actions.add(acceptButton);
        footer.add(actions, BorderLayout.EAST);
        content.add(footer, BorderLayout.SOUTH);

        update.run();

        JBPopup popup = JBPopupFactory.getInstance()
                .createComponentPopupBuilder(content, filter)
                .setTitle(title)
                .setResizable(true)
                .setMovable(true)
                .setRequestFocus(true)
                .setFocusable(true)
                .setCancelOnClickOutside(true)
                .createPopup();
        popupHolder[0] = popup;
        popup.showUnderneathOf(anchor);
        filter.requestFocusInWindow();
    }

    private static int indexOf(@NotNull CollectionListModel<String> model, @NotNull String value) {
        for (int i = 0; i < model.getSize(); i++) {
            if (value.equals(model.getElementAt(i))) {
                return i;
            }
        }
        return -1;
    }
}
