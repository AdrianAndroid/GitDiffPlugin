package com.zhaojian.basediff.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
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
import com.zhaojian.basediff.BaseDiffService;
import git4idea.GitLocalBranch;
import git4idea.GitRemoteBranch;
import git4idea.repo.GitRepository;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.event.DocumentEvent;
import java.awt.BorderLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pick the branch to compare the current working tree against.
 *
 * <p>There is intentionally no commit picker or quick preset here: the product currently only
 * supports "current working tree vs another branch".
 */
public final class CompareBranchDialog extends DialogWrapper {

    private final BaseDiffService myService;
    private final GitRepository myRepo;
    private final CollectionListModel<BranchItem> myModel = new CollectionListModel<>();
    private final JBList<BranchItem> myList = new JBList<>(myModel);
    private final JBTextField myFilterField = new JBTextField();
    private final JBLabel myStatusLabel = new JBLabel();

    private List<BranchItem> myAllBranches = List.of();
    private String mySelectedBranch;

    public CompareBranchDialog(@NotNull Project project,
                               @NotNull GitRepository repo,
                               @NotNull BaseDiffService service) {
        super(project, true);
        myRepo = repo;
        myService = service;
        setTitle("选择对比分支");
        setSize(760, 560);
        loadBranches();
        init();
    }

    public @Nullable String getSelectedBranch() {
        return mySelectedBranch;
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBorder(JBUI.Borders.empty(10));

        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        JBLabel hint = new JBLabel("当前分支 " + myService.getBranchName(myRepo)
                + " · 左侧对比分支的最新提交，右侧为当前工作区（含未提交改动）");
        hint.setForeground(JBColor.GRAY);
        top.add(hint, BorderLayout.NORTH);

        JPanel filterRow = new JPanel(new BorderLayout(8, 0));
        filterRow.setOpaque(false);
        filterRow.add(new JBLabel("搜索分支"), BorderLayout.WEST);
        myFilterField.getEmptyText().setText("按分支名过滤…");
        myFilterField.getDocument().addDocumentListener(new DocumentAdapter() {
            @Override
            protected void textChanged(@NotNull DocumentEvent event) {
                updateModel();
            }
        });
        filterRow.add(myFilterField, BorderLayout.CENTER);
        top.add(filterRow, BorderLayout.CENTER);
        panel.add(top, BorderLayout.NORTH);

        myList.setCellRenderer(new BranchRenderer());
        myList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) {
                    doOKAction();
                }
            }
        });
        panel.add(new JBScrollPane(myList), BorderLayout.CENTER);

        myStatusLabel.setForeground(JBColor.GRAY);
        panel.add(myStatusLabel, BorderLayout.SOUTH);
        return panel;
    }

    @Override
    public @Nullable JComponent getPreferredFocusedComponent() {
        return myFilterField;
    }

    private void loadBranches() {
        String current = myService.getBranchName(myRepo);
        List<BranchItem> branches = new ArrayList<>();
        for (GitLocalBranch branch : myRepo.getBranches().getLocalBranches()) {
            if (!branch.getName().equals(current)) {
                branches.add(new BranchItem(branch.getName(), branch.getFullName(), false));
            }
        }
        for (GitRemoteBranch branch : myRepo.getBranches().getRemoteBranches()) {
            String name = displayName(branch.getFullName());
            if (!name.equals(current) && !contains(branches, name)) {
                branches.add(new BranchItem(name, branch.getFullName(), true));
            }
        }
        branches.sort((a, b) -> {
            if (a.remote != b.remote) {
                return a.remote ? 1 : -1;
            }
            return a.name.compareTo(b.name);
        });
        myAllBranches = branches;

        String preferred = myService.getCompareBranchName(myRepo);
        updateModel();
        for (int i = 0; i < myModel.getSize(); i++) {
            if (myModel.getElementAt(i).name.equals(preferred)) {
                myList.setSelectedIndex(i);
                break;
            }
        }
        if (myList.getSelectedIndex() < 0 && myModel.getSize() > 0) {
            myList.setSelectedIndex(0);
        }
    }

    private static boolean contains(@NotNull List<BranchItem> branches, @NotNull String name) {
        for (BranchItem item : branches) {
            if (item.name.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static @NotNull String displayName(@NotNull String fullName) {
        if (fullName.startsWith("refs/remotes/")) {
            return fullName.substring("refs/remotes/".length());
        }
        if (fullName.startsWith("refs/heads/")) {
            return fullName.substring("refs/heads/".length());
        }
        return fullName;
    }

    private void updateModel() {
        String query = myFilterField.getText().trim().toLowerCase(Locale.ROOT);
        BranchItem selected = myList.getSelectedValue();
        myModel.removeAll();
        for (BranchItem branch : myAllBranches) {
            if (query.isEmpty() || branch.name.toLowerCase(Locale.ROOT).contains(query)) {
                myModel.add(branch);
            }
        }
        if (selected != null && myModel.getSize() > 0) {
            for (int i = 0; i < myModel.getSize(); i++) {
                if (myModel.getElementAt(i).equals(selected)) {
                    myList.setSelectedIndex(i);
                    break;
                }
            }
        }
        if (myList.getSelectedIndex() < 0 && myModel.getSize() > 0) {
            myList.setSelectedIndex(0);
        }
        myStatusLabel.setText(myAllBranches.isEmpty()
                ? "没有可对比的分支"
                : "显示 " + myModel.getSize() + " / " + myAllBranches.size() + " 个分支");
    }

    @Override
    protected void doOKAction() {
        BranchItem selected = myList.getSelectedValue();
        if (selected == null) {
            myStatusLabel.setText("请选择一个分支");
            return;
        }
        mySelectedBranch = selected.name;
        super.doOKAction();
    }

    private static final class BranchItem {
        final String name;
        final String fullName;
        final boolean remote;

        BranchItem(@NotNull String name, @NotNull String fullName, boolean remote) {
            this.name = name;
            this.fullName = fullName;
            this.remote = remote;
        }
    }

    private static final class BranchRenderer extends ColoredListCellRenderer<BranchItem> {
        @Override
        protected void customizeCellRenderer(@NotNull JList<? extends BranchItem> list,
                                             BranchItem branch,
                                             int index,
                                             boolean selected,
                                             boolean hasFocus) {
            append(branch.name, SimpleTextAttributes.REGULAR_ATTRIBUTES);
            if (branch.remote) {
                append("  远程", SimpleTextAttributes.GRAYED_SMALL_ATTRIBUTES);
            }
            setToolTipText(branch.fullName);
        }
    }
}
