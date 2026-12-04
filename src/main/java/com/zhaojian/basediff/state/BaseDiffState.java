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
 * Base commits are remembered per repository root and per branch, so switching
 * branches restores the base commit that was last used on that branch.
 */
@State(name = "BaseDiffState", storages = @Storage("baseDiff.xml"))
public final class BaseDiffState implements PersistentStateComponent<BaseDiffState.State> {

    public static final class State {
        public Map<String, RepoState> repos = new LinkedHashMap<>();
        public String lastRepoPath;
        /** Compare the base with the working tree (including uncommitted changes) instead of HEAD. */
        public Boolean includeWorkingTree;
    }

    public static final class RepoState {
        public Map<String, String> baseByBranch = new LinkedHashMap<>();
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

    public synchronized @NotNull Map<String, String> getKnownBases(@NotNull String repoPath) {
        RepoState rs = myState.repos.get(repoPath);
        if (rs == null || rs.baseByBranch == null) {
            return Map.of();
        }
        return new LinkedHashMap<>(rs.baseByBranch);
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
}
