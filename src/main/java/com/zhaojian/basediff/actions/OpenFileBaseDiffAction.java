package com.zhaojian.basediff.actions;

import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Computable;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.zhaojian.basediff.BaseDiffService;
import git4idea.repo.GitRepository;
import git4idea.repo.GitRepositoryManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Editor context menu: open Base Diff for the current file.
 *
 * <p>The base/target branches are the ones already persisted for that repository and current branch,
 * so this entry point does not ask the user to choose anything.
 */
public final class OpenFileBaseDiffAction extends DumbAwareAction {

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        VirtualFile file = resolveFile(event);
        if (project == null || file == null) {
            return;
        }
        GitRepository repo = findRepository(project, file);
        if (repo == null) {
            return;
        }
        String relativePath = FileUtil.getRelativePath(repo.getRoot().getPath(), file.getPath(), '/');
        if (relativePath == null) {
            return;
        }

        ToolWindow window = ToolWindowManager.getInstance(project).getToolWindow("BaseDiff");
        if (window != null) {
            window.show();
        }
        project.getService(BaseDiffService.class).openFile(repo, relativePath);
    }

    @Override
    public void update(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        VirtualFile file = resolveFile(event);
        boolean enabled = project != null && file != null && findRepository(project, file) != null;
        event.getPresentation().setEnabledAndVisible(enabled);
    }

    private static @Nullable VirtualFile resolveFile(@NotNull AnActionEvent event) {
        VirtualFile file = event.getData(CommonDataKeys.VIRTUAL_FILE);
        if (file != null) {
            return file.isDirectory() ? null : file;
        }
        Editor editor = event.getData(CommonDataKeys.EDITOR);
        if (editor == null) {
            return null;
        }
        Document document = editor.getDocument();
        return ApplicationManager.getApplication().runReadAction(
                (Computable<VirtualFile>) () -> FileDocumentManager.getInstance().getFile(document));
    }

    private static @Nullable GitRepository findRepository(@NotNull Project project, @NotNull VirtualFile file) {
        String path = file.getPath();
        GitRepository best = null;
        int bestLength = -1;
        for (GitRepository repo : GitRepositoryManager.getInstance(project).getRepositories()) {
            String root = repo.getRoot().getPath();
            if (!path.equals(root) && !path.startsWith(root + "/")) {
                continue;
            }
            if (root.length() > bestLength) {
                best = repo;
                bestLength = root.length();
            }
        }
        return best;
    }
}
