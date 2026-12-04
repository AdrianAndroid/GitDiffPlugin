package com.zhaojian.basediff.ui;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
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
import git4idea.commands.Git;
import git4idea.commands.GitCommand;
import git4idea.commands.GitCommandResult;
import git4idea.commands.GitLineHandler;
import git4idea.GitLocalBranch;
import git4idea.GitRemoteBranch;
import git4idea.repo.GitRepository;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.event.DocumentEvent;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Searchable commit picker with quick presets (branch point, previous base).
 */
public final class BaseCommitPickerDialog extends DialogWrapper {

    private final Project myProject;
    private final GitRepository myRepo;
    private final BaseDiffService myService;

    private static final Logger LOG = Logger.getInstance(BaseCommitPickerDialog.class);

    private final CollectionListModel<CommitItem> myCommitModel = new CollectionListModel<>();
    private final JBList<CommitItem> myCommitList = new JBList<>(myCommitModel);
    private final JBTextField myFilterField = new JBTextField();
    private final JBTextField myCustomRefField = new JBTextField();
    private final JBLabel myStatusLabel = new JBLabel();
    private final JButton myBranchPointButton = new JButton();
    private final JButton myLastBaseButton = new JButton();
    private final JComboBox<String> myBranchCombo = new ComboBox<>();

    private List<CommitItem> myAllCommits = List.of();
    private String mySelectedBase;

    public BaseCommitPickerDialog(@NotNull Project project,
                                  @NotNull GitRepository repo,
                                  @NotNull BaseDiffService service) {
        super(project, true);
        myProject = project;
        myRepo = repo;
        myService = service;

        setTitle("选择基准提交");
        setSize(860, 620);
        init();
        initPresets();
        loadCommits();
    }

    public @Nullable String getSelectedBase() {
        return mySelectedBase;
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBorder(JBUI.Borders.empty(8));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setOpaque(false);

        myFilterField.getEmptyText().setText("搜索提交信息 / 作者 / hash");
        myFilterField.getDocument().addDocumentListener(new DocumentAdapter() {
            @Override
            protected void textChanged(@NotNull DocumentEvent event) {
                updateCommitModel();
            }
        });
        JPanel filterRow = new JPanel(new BorderLayout(8, 0));
        filterRow.setOpaque(false);
        filterRow.add(new JBLabel("搜索"), BorderLayout.WEST);
        filterRow.add(myFilterField, BorderLayout.CENTER);
        top.add(filterRow);
        top.add(Box.createVerticalStrut(6));

        JPanel presets = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        presets.setOpaque(false);
        presets.add(new JBLabel("快速预设："));
        presets.add(myBranchPointButton);
        presets.add(myLastBaseButton);
        top.add(presets);

        JPanel branchRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        branchRow.setOpaque(false);
        branchRow.add(new JBLabel("以另一个分支为基点："));
        myBranchCombo.setToolTipText("选择分支后，将以该分支当前最新提交作为基点");
        branchRow.add(myBranchCombo);
        top.add(branchRow);

        panel.add(top, BorderLayout.NORTH);

        myCommitList.setCellRenderer(new CommitRenderer());
        panel.add(new JBScrollPane(myCommitList), BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(0, 4));
        south.setOpaque(false);
        JPanel refRow = new JPanel(new BorderLayout(8, 0));
        refRow.setOpaque(false);
        refRow.add(new JBLabel("或输入 hash / tag / 分支"), BorderLayout.WEST);
        myCustomRefField.getEmptyText().setText("例如 v2.3.0、origin/main、8f7a1b2");
        refRow.add(myCustomRefField, BorderLayout.CENTER);
        south.add(refRow, BorderLayout.NORTH);
        myStatusLabel.setForeground(JBColor.GRAY);
        south.add(myStatusLabel, BorderLayout.SOUTH);
        panel.add(south, BorderLayout.SOUTH);

        return panel;
    }

    @Override
    public @Nullable JComponent getPreferredFocusedComponent() {
        return myFilterField;
    }

    private void initPresets() {
        String defaultBranch = myService.findDefaultBranch(myRepo);
        if (defaultBranch == null) {
            myBranchPointButton.setText("与默认分支的分支点（未找到）");
            myBranchPointButton.setEnabled(false);
        } else {
            myBranchPointButton.setText("与 " + defaultBranch + " 的分支点");
            myBranchPointButton.addActionListener(e -> computeBranchPoint(defaultBranch));
        }

        initBranchCombo();

        String lastBase = myService.getBaseHash(myRepo);
        if (lastBase == null) {
            myLastBaseButton.setText("上次使用的基点（无）");
            myLastBaseButton.setEnabled(false);
        } else {
            myLastBaseButton.setText("上次使用的基点 " + BaseDiffService.shortHash(lastBase));
            myLastBaseButton.addActionListener(e -> {
                myCustomRefField.setText(lastBase);
                myStatusLabel.setText("已填入上次使用的基点");
            });
        }
    }

    private void initBranchCombo() {
        myBranchCombo.addItem("选择分支…");
        List<String> branches = new ArrayList<>();
        for (GitLocalBranch branch : myRepo.getBranches().getLocalBranches()) {
            branches.add(branch.getFullName());
        }
        for (GitRemoteBranch branch : myRepo.getBranches().getRemoteBranches()) {
            branches.add(branch.getFullName());
        }
        branches.sort(String::compareTo);
        for (String branch : branches) {
            myBranchCombo.addItem(branch);
        }
        myBranchCombo.addActionListener(e -> {
            Object selected = myBranchCombo.getSelectedItem();
            if (selected == null || myBranchCombo.getSelectedIndex() <= 0) {
                return;
            }
            String branch = selected.toString();
            myCustomRefField.setText(branch);
            myStatusLabel.setText("已选择分支 " + branch + "，OK 后使用该分支最新提交");
        });
    }

    private void computeBranchPoint(@NotNull String defaultBranch) {
        myBranchPointButton.setEnabled(false);
        myStatusLabel.setText("正在计算与 " + defaultBranch + " 的分支点…");
        ProgressManager.getInstance().run(new Task.Backgroundable(myProject, "Base Diff: 计算分支点", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                String hash = myService.resolveMergeBase(myRepo, defaultBranch);
                ApplicationManager.getApplication().invokeLater(() -> {
                    if (!isShowing()) {
                        return;
                    }
                    myBranchPointButton.setEnabled(true);
                    if (hash == null) {
                        myStatusLabel.setText("未找到与 " + defaultBranch + " 的共同祖先");
                    } else {
                        mySelectedBase = hash;
                        myCustomRefField.setText(hash);
                        myStatusLabel.setText("已选择与 " + defaultBranch + " 的分支点");
                    }
                }, ModalityState.any());
            }
        });
    }

    private void loadCommits() {
        myStatusLabel.setText("正在加载提交列表…");
        ProgressManager.getInstance().run(new Task.Backgroundable(myProject, "Base Diff: 加载提交", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                LOG.info("Base Diff: loading commits for " + myRepo.getRoot().getPath());
                List<CommitItem> commits = new ArrayList<>();
                String error = null;
                try {
                    GitLineHandler handler = new GitLineHandler(myProject, myRepo.getRoot(), GitCommand.LOG);
                    handler.addParameters("--date-order", "--max-count=300",
                            "--format=%H%x1F%at%x1F%an%x1F%s", "HEAD");
                    GitCommandResult result = Git.getInstance().runCommand(handler);
                    if (!result.success()) {
                        error = result.getErrorOutputAsJoinedString();
                    } else {
                        for (String line : result.getOutput()) {
                            String[] parts = line.split("\u001F", 4);
                            if (parts.length < 4) {
                                continue;
                            }
                            long time = 0;
                            try {
                                time = Long.parseLong(parts[1].trim()) * 1000L;
                            } catch (NumberFormatException ignored) {
                            }
                            commits.add(new CommitItem(parts[0], parts[2], time, parts[3]));
                        }
                    }
                } catch (Exception e) {
                    error = e.getMessage() == null ? e.toString() : e.getMessage();
                }
                LOG.info("Base Diff: loaded " + commits.size() + " commits, error=" + error);
                final List<CommitItem> finalCommits = commits;
                final String finalError = error;
                ApplicationManager.getApplication().invokeLater(() -> {
                    if (finalCommits.isEmpty() && finalError != null) {
                        myStatusLabel.setText("加载提交失败：" + finalError);
                        return;
                    }
                    myAllCommits = finalCommits;
                    updateCommitModel();
                }, ModalityState.any());
            }
        });
    }

    private void updateCommitModel() {
        String query = myFilterField.getText().trim().toLowerCase(Locale.ROOT);
        List<CommitItem> filtered = new ArrayList<>();
        for (CommitItem commit : myAllCommits) {
            if (matches(commit, query)) {
                filtered.add(commit);
            }
        }

        myCommitModel.removeAll();
        for (CommitItem commit : filtered) {
            myCommitModel.add(commit);
        }
        if (!filtered.isEmpty() && myCommitList.getSelectedIndex() < 0) {
            myCommitList.setSelectedIndex(0);
        }
        myStatusLabel.setText("显示 " + filtered.size() + " / " + myAllCommits.size() + " 个提交");
    }

    private static boolean matches(@NotNull CommitItem commit, @NotNull String query) {
        if (query.isEmpty()) {
            return true;
        }
        return commit.subject.toLowerCase(Locale.ROOT).contains(query)
                || commit.author.toLowerCase(Locale.ROOT).contains(query)
                || commit.hash.startsWith(query);
    }

    @Override
    protected void doOKAction() {
        String ref = myCustomRefField.getText().trim();
        if (ref.isEmpty()) {
            CommitItem selected = myCommitList.getSelectedValue();
            if (selected == null) {
                myStatusLabel.setText("请选择一个提交，或输入一个引用");
                return;
            }
            ref = selected.hash;
        }

        final String refToResolve = ref;
        myStatusLabel.setText("正在验证引用 " + refToResolve + " …");
        ProgressManager.getInstance().run(new Task.Backgroundable(myProject, "Base Diff: 验证引用", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                String hash = myService.resolveRef(myRepo, refToResolve);
                ApplicationManager.getApplication().invokeLater(() -> {
                    if (!isShowing()) {
                        return;
                    }
                    if (hash == null) {
                        myStatusLabel.setText("无法解析引用：" + refToResolve);
                        return;
                    }
                    mySelectedBase = hash;
                    BaseCommitPickerDialog.super.doOKAction();
                }, ModalityState.any());
            }
        });
    }

    private static final class CommitItem {
        final String hash;
        final String author;
        final long time;
        final String subject;

        CommitItem(@NotNull String hash, @NotNull String author, long time, @NotNull String subject) {
            this.hash = hash;
            this.author = author;
            this.time = time;
            this.subject = subject;
        }
    }

    private static final class CommitRenderer extends ColoredListCellRenderer<CommitItem> {
        private final SimpleDateFormat myFormat = new SimpleDateFormat("MM-dd HH:mm");

        @Override
        protected void customizeCellRenderer(@NotNull JList<? extends CommitItem> list,
                                             CommitItem commit,
                                             int index,
                                             boolean selected,
                                             boolean hasFocus) {
            append(BaseDiffService.shortHash(commit.hash), SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES);
            append("  " + commit.author, SimpleTextAttributes.REGULAR_ATTRIBUTES);
            append("  " + myFormat.format(new Date(commit.time)),
                    SimpleTextAttributes.GRAYED_SMALL_ATTRIBUTES);
            append("  " + commit.subject, SimpleTextAttributes.REGULAR_ATTRIBUTES);
        }
    }
}
