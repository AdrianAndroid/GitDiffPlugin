package com.zhaojian.basediff.state;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Project-level persistent state.
 *
 * The comparison branch is remembered per repository root and per current branch,
 * so switching branches restores the branch that was last compared on it.
 */
@State(name = "BaseDiffState", storages = @Storage("baseDiff.xml"))
public final class BaseDiffState implements PersistentStateComponent<BaseDiffState.State> {

    public static final class State {
        public Map<String, RepoState> repos = new LinkedHashMap<>();
        public String lastRepoPath;
        /** Compare the base with the working tree (including uncommitted changes) instead of HEAD. */
        public Boolean includeWorkingTree;
        /** Changed-files tree as a floating drawer over the diff. */
        public Boolean fileDrawerExpanded;
        public Boolean fileDrawerPinned;
        public Integer fileDrawerWidth;
        /** Last file shown in the continuous view, per repository root. */
        public Map<String, String> lastFileByRepo = new LinkedHashMap<>();
        /** Files whose diff block the user collapsed, per repository root. */
        public Map<String, java.util.List<String>> collapsedFilesByRepo = new LinkedHashMap<>();
    }

    public static final class RepoState {
        /** Legacy commit-based bases, kept for state compatibility. */
        public Map<String, String> baseByBranch = new LinkedHashMap<>();
        /** Legacy single-branch comparison, kept for state compatibility. */
        public Map<String, String> compareBranchByBranch = new LinkedHashMap<>();
        /** Left side of the comparison: the baseline branch. */
        public String baseBranch;
        /** current branch -> right side of the comparison (defaults to the current branch). */
        public Map<String, String> targetBranchByBranch = new LinkedHashMap<>();
    }

    private State myState = new State();

    public static BaseDiffState getInstance(@NotNull Project project) {
        return project.getService(BaseDiffState.class);
    }

    @Override
    public @NotNull State getState() {
        return myState;
    }

    @Override
    public void loadState(@NotNull State state) {
        myState = state;
        if (myState.repos == null) {
            myState.repos = new LinkedHashMap<>();
        }
    }

    public synchronized @Nullable String getBase(@NotNull String repoPath, @NotNull String branch) {
        RepoState rs = myState.repos.get(repoPath);
        if (rs == null || rs.baseByBranch == null) {
            return null;
        }
        String hash = rs.baseByBranch.get(branch);
        return hash == null || hash.isBlank() ? null : hash;
    }

    public synchronized void setBase(@NotNull String repoPath, @NotNull String branch, @Nullable String hash) {
        RepoState rs = myState.repos.computeIfAbsent(repoPath, k -> new RepoState());
        if (rs.baseByBranch == null) {
            rs.baseByBranch = new LinkedHashMap<>();
        }
        if (hash == null || hash.isBlank()) {
            rs.baseByBranch.remove(branch);
        } else {
            rs.baseByBranch.put(branch, hash);
        }
    }

    public synchronized @Nullable String getCompareBranch(@NotNull String repoPath, @NotNull String currentBranch) {
        RepoState rs = myState.repos.get(repoPath);
        if (rs == null || rs.compareBranchByBranch == null) {
            return null;
        }
        String branch = rs.compareBranchByBranch.get(currentBranch);
        return branch == null || branch.isBlank() ? null : branch;
    }

    public synchronized void setCompareBranch(@NotNull String repoPath, @NotNull String currentBranch, @Nullable String compareBranch) {
        RepoState rs = myState.repos.computeIfAbsent(repoPath, k -> new RepoState());
        if (rs.compareBranchByBranch == null) {
            rs.compareBranchByBranch = new LinkedHashMap<>();
        }
        if (compareBranch == null || compareBranch.isBlank()) {
            rs.compareBranchByBranch.remove(currentBranch);
        } else {
            rs.compareBranchByBranch.put(currentBranch, compareBranch);
        }
    }

    public synchronized @NotNull Map<String, String> getKnownBases(@NotNull String repoPath) {
        RepoState rs = myState.repos.get(repoPath);
        if (rs == null || rs.baseByBranch == null) {
            return Map.of();
        }
        return new LinkedHashMap<>(rs.baseByBranch);
    }

    public synchronized @Nullable String getBaseBranch(@NotNull String repoPath) {
        RepoState rs = myState.repos.get(repoPath);
        if (rs == null || rs.baseBranch == null || rs.baseBranch.isBlank()) {
            return null;
        }
        return rs.baseBranch;
    }

    public synchronized void setBaseBranch(@NotNull String repoPath, @Nullable String branch) {
        RepoState rs = myState.repos.computeIfAbsent(repoPath, k -> new RepoState());
        rs.baseBranch = branch == null || branch.isBlank() ? null : branch;
    }

    public synchronized @Nullable String getTargetBranch(@NotNull String repoPath, @NotNull String currentBranch) {
        RepoState rs = myState.repos.get(repoPath);
        if (rs == null || rs.targetBranchByBranch == null) {
            return null;
        }
        String branch = rs.targetBranchByBranch.get(currentBranch);
        return branch == null || branch.isBlank() ? null : branch;
    }

    public synchronized void setTargetBranch(@NotNull String repoPath,
                                             @NotNull String currentBranch,
                                             @Nullable String targetBranch) {
        RepoState rs = myState.repos.computeIfAbsent(repoPath, k -> new RepoState());
        if (rs.targetBranchByBranch == null) {
            rs.targetBranchByBranch = new LinkedHashMap<>();
        }
        if (targetBranch == null || targetBranch.isBlank()) {
            rs.targetBranchByBranch.remove(currentBranch);
        } else {
            rs.targetBranchByBranch.put(currentBranch, targetBranch);
        }
    }

    public synchronized @Nullable String getLastRepoPath() {
        return myState.lastRepoPath;
    }

    public synchronized void setLastRepoPath(@NotNull String repoPath) {
        myState.lastRepoPath = repoPath;
    }

    public synchronized boolean isIncludeWorkingTree() {
        return Boolean.TRUE.equals(myState.includeWorkingTree);
    }

    public synchronized void setIncludeWorkingTree(boolean includeWorkingTree) {
        myState.includeWorkingTree = includeWorkingTree;
    }

    public synchronized boolean isFileDrawerExpanded() {
        return Boolean.TRUE.equals(myState.fileDrawerExpanded);
    }

    public synchronized void setFileDrawerExpanded(boolean expanded) {
        myState.fileDrawerExpanded = expanded;
    }

    public synchronized boolean isFileDrawerPinned() {
        return Boolean.TRUE.equals(myState.fileDrawerPinned);
    }

    public synchronized void setFileDrawerPinned(boolean pinned) {
        myState.fileDrawerPinned = pinned;
    }

    public synchronized int getFileDrawerWidth() {
        Integer width = myState.fileDrawerWidth;
        return width == null ? 360 : Math.max(240, Math.min(width, 900));
    }

    public synchronized void setFileDrawerWidth(int width) {
        myState.fileDrawerWidth = Math.max(240, Math.min(width, 900));
    }

    public synchronized @Nullable String getLastFile(@NotNull String repoPath) {
        if (myState.lastFileByRepo == null) {
            return null;
        }
        String path = myState.lastFileByRepo.get(repoPath);
        return path == null || path.isBlank() ? null : path;
    }

    public synchronized @NotNull java.util.Set<String> getCollapsedFiles(@NotNull String repoPath) {
        if (myState.collapsedFilesByRepo == null) {
            return java.util.Set.of();
        }
        java.util.List<String> files = myState.collapsedFilesByRepo.get(repoPath);
        return files == null ? java.util.Set.of() : new java.util.LinkedHashSet<>(files);
    }

    public synchronized void setCollapsedFiles(@NotNull String repoPath,
                                               @NotNull java.util.Set<String> relativePaths) {
        if (myState.collapsedFilesByRepo == null) {
            myState.collapsedFilesByRepo = new LinkedHashMap<>();
        }
        if (relativePaths.isEmpty()) {
            myState.collapsedFilesByRepo.remove(repoPath);
        } else {
            myState.collapsedFilesByRepo.put(repoPath, new java.util.ArrayList<>(relativePaths));
        }
    }

    public synchronized void setLastFile(@NotNull String repoPath, @Nullable String relativePath) {
        if (myState.lastFileByRepo == null) {
            myState.lastFileByRepo = new LinkedHashMap<>();
        }
        if (relativePath == null || relativePath.isBlank()) {
            myState.lastFileByRepo.remove(repoPath);
        } else {
            myState.lastFileByRepo.put(repoPath, relativePath);
        }
    }
}
