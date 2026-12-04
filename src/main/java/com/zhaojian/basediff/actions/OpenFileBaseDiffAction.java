package com.zhaojian.basediff.actions;

import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.pom.Navigatable;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Computable;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsDataKeys;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.zhaojian.basediff.BaseDiffService;
import git4idea.repo.GitRepository;
import git4idea.repo.GitRepositoryManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Editor / changes-view context menu: open Base Diff for the selected file.
 *
 * <p>The base/target branches are the ones already persisted for that repository and current branch,
 * so this entry point does not ask the user to choose anything.
 */
public final class OpenFileBaseDiffAction extends DumbAwareAction {

    private static final Logger LOG = Logger.getInstance(OpenFileBaseDiffAction.class);

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        String path = resolvePath(event);
        if (project == null || path == null) {
            return;
        }
        GitRepository repo = findRepository(project, path);
        if (repo == null) {
            return;
        }
        String relativePath = FileUtil.getRelativePath(repo.getRoot().getPath(), path, '/');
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
        String path = resolvePath(event);
        boolean enabled = project != null && path != null && findRepository(project, path) != null;
        // Keep the item visible even when the current context has no file, otherwise the whole
        // entry silently disappears in views whose data keys we did not recognise.
        event.getPresentation().setVisible(true);
        event.getPresentation().setEnabled(enabled);
        if (!enabled && project != null) {
            LOG.info("Base Diff menu context: vf=" + (event.getData(CommonDataKeys.VIRTUAL_FILE) != null)
                    + ", vcsVf=" + (event.getData(VcsDataKeys.VCS_VIRTUAL_FILE) != null)
                    + ", filePath=" + (event.getData(VcsDataKeys.FILE_PATH) != null)
                    + ", currentChange=" + (event.getData(VcsDataKeys.CURRENT_CHANGE) != null)
                    + ", selectedChanges=" + (event.getData(VcsDataKeys.SELECTED_CHANGES) != null)
                    + ", place=" + event.getPlace());
        }
    }

    /**
     * The editor popup exposes CommonDataKeys.VIRTUAL_FILE; the commit/changes view exposes
     * VcsDataKeys.VCS_VIRTUAL_FILE / FILE_PATH instead. Resolve all of them so the same action
     * works in both places, including deleted files that only have a FilePath.
     */
    private static @Nullable String resolvePath(@NotNull AnActionEvent event) {
        VirtualFile file = event.getData(CommonDataKeys.VIRTUAL_FILE);
        if (file == null) {
            file = event.getData(VcsDataKeys.VCS_VIRTUAL_FILE);
        }
        if (file == null) {
            file = event.getData(VcsDataKeys.CURRENT_UNVERSIONED);
        }
        if (file != null && !file.isDirectory()) {
            return file.getPath();
        }

        VirtualFile[] files = event.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY);
        if (files != null) {
            for (VirtualFile candidate : files) {
                if (!candidate.isDirectory()) {
                    return candidate.getPath();
                }
            }
        }
        Navigatable navigatable = event.getData(CommonDataKeys.NAVIGATABLE);
        if (navigatable instanceof VirtualFile navigatableFile && !navigatableFile.isDirectory()) {
            return navigatableFile.getPath();
        }
        Change currentChange = event.getData(VcsDataKeys.CURRENT_CHANGE);
        String changePath = pathOf(currentChange);
        if (changePath != null) {
            return changePath;
        }
        Change[] selectedChanges = event.getData(VcsDataKeys.SELECTED_CHANGES);
        if (selectedChanges != null) {
            for (Change change : selectedChanges) {
                String candidate = pathOf(change);
                if (candidate != null) {
                    return candidate;
                }
            }
        }
        Change[] detailChanges = event.getData(VcsDataKeys.SELECTED_CHANGES_IN_DETAILS);
        if (detailChanges != null) {
            for (Change change : detailChanges) {
                String candidate = pathOf(change);
                if (candidate != null) {
                    return candidate;
                }
            }
        }
        FilePath filePath = event.getData(VcsDataKeys.FILE_PATH);
        if (filePath != null) {
            return filePath.getPath();
        }
        Iterable<FilePath> paths = event.getData(VcsDataKeys.FILE_PATHS);
        if (paths != null) {
            for (FilePath candidate : paths) {
                return candidate.getPath();
            }
        }

        Editor editor = event.getData(CommonDataKeys.EDITOR);
        if (editor != null) {
            Document document = editor.getDocument();
            VirtualFile documentFile = ApplicationManager.getApplication().runReadAction(
                    (Computable<VirtualFile>) () -> FileDocumentManager.getInstance().getFile(document));
            return documentFile == null ? null : documentFile.getPath();
        }
        return null;
    }

    private static @Nullable String pathOf(@Nullable Change change) {
        if (change == null) {
            return null;
        }
        if (change.getAfterRevision() != null && change.getAfterRevision().getFile() != null) {
            return change.getAfterRevision().getFile().getPath();
        }
        if (change.getBeforeRevision() != null && change.getBeforeRevision().getFile() != null) {
            return change.getBeforeRevision().getFile().getPath();
        }
        return null;
    }

    private static @Nullable GitRepository findRepository(@NotNull Project project, @NotNull String path) {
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
