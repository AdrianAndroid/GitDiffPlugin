package com.zhaojian.basediff.actions;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.vcs.log.CommitId;
import com.intellij.vcs.log.VcsLogCommitSelection;
import com.intellij.vcs.log.VcsLogDataKeys;
import com.zhaojian.basediff.BaseDiffService;
import git4idea.repo.GitRepository;
import git4idea.repo.GitRepositoryManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Action contributed to the Git Log context menu. Pins the selected commit as the
 * base commit of the current repository/branch and opens the tool window.
 */
public final class SetBaseCommitAction extends DumbAwareAction {

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.EDT;
    }

    @Override
    public void update(@NotNull AnActionEvent event) {
        VcsLogCommitSelection selection = event.getData(VcsLogDataKeys.VCS_LOG_COMMIT_SELECTION);
        boolean visible = event.getProject() != null
                && selection != null
                && selection.getCommits().size() == 1;
        event.getPresentation().setEnabledAndVisible(visible);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        if (project == null) {
            return;
        }
        VcsLogCommitSelection selection = event.getData(VcsLogDataKeys.VCS_LOG_COMMIT_SELECTION);
        if (selection == null || selection.getCommits().size() != 1) {
            return;
        }
        CommitId commit = selection.getCommits().get(0);
        GitRepository repo = findRepository(project, commit.getRoot());
        if (repo == null) {
            return;
        }

        BaseDiffService service = project.getService(BaseDiffService.class);
        service.selectRepo(repo.getRoot().getPath());
        service.setBase(repo, commit.getHash().asString());

        ToolWindow window = ToolWindowManager.getInstance(project).getToolWindow("BaseDiff");
        if (window != null) {
            window.show();
        }
    }

    public static @Nullable GitRepository findRepository(@NotNull Project project, @Nullable VirtualFile root) {
        if (root == null) {
            return null;
        }
        for (GitRepository repo : GitRepositoryManager.getInstance(project).getRepositories()) {
            if (repo.getRoot().equals(root)) {
                return repo;
            }
        }
        return null;
    }
}
