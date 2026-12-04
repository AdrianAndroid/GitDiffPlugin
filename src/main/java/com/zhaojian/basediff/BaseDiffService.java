package com.zhaojian.basediff;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.FileStatus;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vcs.changes.ContentRevision;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vcs.changes.CurrentContentRevision;
import com.intellij.vcsUtil.VcsUtil;
import com.intellij.util.Alarm;
import com.intellij.util.messages.Topic;
import com.intellij.vcs.log.VcsCommitMetadata;
import git4idea.GitBranch;
import git4idea.GitLocalBranch;
import git4idea.GitRemoteBranch;
import git4idea.GitRevisionNumber;
import git4idea.changes.GitChangeUtils;
import git4idea.commands.Git;
import git4idea.commands.GitCommand;
import git4idea.commands.GitCommandResult;
import git4idea.commands.GitLineHandler;
import git4idea.history.GitHistoryUtils;
import git4idea.repo.GitRepository;
import git4idea.repo.GitRepositoryChangeListener;
import git4idea.repo.GitRepositoryManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Core service: resolves the base commit for the current repository/branch and
 * computes the aggregated diff {@code base..HEAD} plus per-file line statistics.
 *
 * <p>All computation happens on background threads. Results are published on the
 * EDT through {@link #TOPIC}.
 */
public final class BaseDiffService implements Disposable {

    public enum Status {
        NO_REPO,
        NO_BASE,
        EMPTY_REPO,
        INVALID_BASE,
        READY
    }

    public interface Listener {
        void snapshotChanged(@NotNull Snapshot snapshot);
    }

    public static final Topic<Listener> TOPIC =
            new Topic<>("com.zhaojian.basediff.snapshot", Listener.class, Topic.BroadcastDirection.NONE);

    public static final class LineStats {
        public final int added;
        public final int deleted;

        public LineStats(int added, int deleted) {
            this.added = added;
            this.deleted = deleted;
        }
    }

    public static final class Snapshot {
        public final Status status;
        public final String repoPath;
        public final String branch;
        public final String compareBranch;
        public final String baseHash;
        public final String headHash;
        public final String baseSubject;
        public final String baseAuthor;
        public final long baseTime;
        public final List<Change> changes;
        public final Map<String, LineStats> stats;
        public final int newCommits;
        /** True when the diff target is the working tree (base..working tree) instead of HEAD. */
        public final boolean includeWorkingTree;
        /** True when the user explicitly requested this refresh (not a background auto-refresh). */
        public final boolean manual;
        public final String message;

        Snapshot(@NotNull Status status,
                 @Nullable String repoPath,
                 @Nullable String branch,
                 @Nullable String compareBranch,
                 @Nullable String baseHash,
                 @Nullable String headHash,
                 @Nullable String baseSubject,
                 @Nullable String baseAuthor,
                 long baseTime,
                 @NotNull List<Change> changes,
                 @NotNull Map<String, LineStats> stats,
                 int newCommits,
                 boolean includeWorkingTree,
                 boolean manual,
                 @Nullable String message) {
            this.status = status;
            this.repoPath = repoPath;
            this.branch = branch;
            this.compareBranch = compareBranch;
            this.baseHash = baseHash;
            this.headHash = headHash;
            this.baseSubject = baseSubject;
            this.baseAuthor = baseAuthor;
            this.baseTime = baseTime;
            this.changes = changes;
            this.stats = stats;
            this.newCommits = newCommits;
            this.includeWorkingTree = includeWorkingTree;
            this.manual = manual;
            this.message = message;
        }
    }

    private final Project myProject;
    private final com.zhaojian.basediff.state.BaseDiffState myState;
    private final Alarm myAlarm;

    private Snapshot mySnapshot;
    private String mySelectedRepoPath;
    private boolean mySnapshotMode;
    private volatile boolean myIncludeWorkingTree;
    private int myGeneration;

    public BaseDiffService(@NotNull Project project) {
        myProject = project;
        myState = com.zhaojian.basediff.state.BaseDiffState.getInstance(project);
        myAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        mySelectedRepoPath = myState.getLastRepoPath();
        myIncludeWorkingTree = true; // branch comparison always includes the working tree

        project.getMessageBus().connect(this).subscribe(GitRepository.GIT_REPO_CHANGE, new GitRepositoryChangeListener() {
            @Override
            public void repositoryChanged(@NotNull GitRepository repository) {
                onRepositoryChanged(repository);
            }
        });
    }

    // ---------------------------------------------------------------- state

    public @NotNull List<GitRepository> getRepositories() {
        List<GitRepository> repos = new ArrayList<>(GitRepositoryManager.getInstance(myProject).getRepositories());
        repos.sort(Comparator.comparing(r -> r.getRoot().getPath()));
        return repos;
    }

    public @Nullable GitRepository getSelectedRepo() {
        List<GitRepository> repos = getRepositories();
        if (repos.isEmpty()) {
            return null;
        }
        if (mySelectedRepoPath != null) {
            for (GitRepository repo : repos) {
                if (repo.getRoot().getPath().equals(mySelectedRepoPath)) {
                    return repo;
                }
            }
        }
        GitRepository repo = repos.get(0);
        mySelectedRepoPath = repo.getRoot().getPath();
        return repo;
    }

    public void selectRepo(@NotNull String repoPath) {
        mySelectedRepoPath = repoPath;
        myState.setLastRepoPath(repoPath);
    }

    public @NotNull String getBranchName(@NotNull GitRepository repo) {
        String name = repo.getCurrentBranchName();
        return name == null || name.isBlank() ? "DETACHED" : name;
    }

    public @NotNull String getCompareBranchName(@NotNull GitRepository repo) {
        String current = getBranchName(repo);
        String stored = myState.getCompareBranch(repo.getRoot().getPath(), current);
        if (stored != null) {
            return stored;
        }
        String suggested = suggestCompareBranch(repo);
        return suggested == null ? "" : suggested;
    }

    public void setCompareBranch(@NotNull GitRepository repo, @NotNull String compareBranch) {
        String repoPath = repo.getRoot().getPath();
        mySelectedRepoPath = repoPath;
        myState.setCompareBranch(repoPath, getBranchName(repo), compareBranch);
        myState.setLastRepoPath(repoPath);
        requestRefresh(true);
    }

    public @NotNull List<String> getComparableBranches(@NotNull GitRepository repo) {
        String current = getBranchName(repo);
        List<String> result = new ArrayList<>();
        for (GitLocalBranch branch : repo.getBranches().getLocalBranches()) {
            String name = branch.getName();
            if (!name.equals(current)) {
                result.add(name);
            }
        }
        for (GitRemoteBranch branch : repo.getBranches().getRemoteBranches()) {
            String name = displayBranchName(branch);
            if (!name.equals(current) && !result.contains(name)) {
                result.add(name);
            }
        }
        result.sort(String::compareTo);
        return result;
    }

    public @Nullable String suggestCompareBranch(@NotNull GitRepository repo) {
        String current = getBranchName(repo);
        for (GitLocalBranch branch : repo.getBranches().getLocalBranches()) {
            if (branch.getName().equals(current)) {
                GitRemoteBranch tracked = branch.findTrackedBranch(repo);
                if (tracked != null) {
                    return displayBranchName(tracked);
                }
            }
        }
        List<String> candidates = getComparableBranches(repo);
        for (String preferred : List.of("origin/main", "origin/master", "origin/develop",
                "main", "develop", "master")) {
            if (candidates.contains(preferred)) {
                return preferred;
            }
        }
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    private static @NotNull String displayBranchName(@NotNull GitBranch branch) {
        String full = branch.getFullName();
        if (full.startsWith("refs/remotes/")) {
            return full.substring("refs/remotes/".length());
        }
        if (full.startsWith("refs/heads/")) {
            return full.substring("refs/heads/".length());
        }
        return branch.getName();
    }

    public boolean isSnapshotMode() {
        return mySnapshotMode;
    }

    public boolean isIncludeWorkingTree() {
        return true;
    }

    public void setIncludeWorkingTree(boolean includeWorkingTree) {
        if (myIncludeWorkingTree == includeWorkingTree) {
            return;
        }
        myIncludeWorkingTree = includeWorkingTree;
        myState.setIncludeWorkingTree(includeWorkingTree);
        requestRefresh(true);
    }

    public void setSnapshotMode(boolean snapshotMode) {
        mySnapshotMode = snapshotMode;
    }

    public @Nullable Snapshot getSnapshot() {
        return mySnapshot;
    }

    // ---------------------------------------------------------------- refresh

    public void requestRefresh(boolean manual) {
        doRefresh(manual);
    }

    private void onRepositoryChanged(@NotNull GitRepository repository) {
        if (mySnapshotMode) {
            return;
        }
        if (mySelectedRepoPath != null && !mySelectedRepoPath.equals(repository.getRoot().getPath())) {
            return;
        }
        myAlarm.cancelAllRequests();
        myAlarm.addRequest(() -> requestRefresh(false), 500);
    }

    private void doRefresh(boolean manual) {
        final int generation = ++myGeneration;
        GitRepository repo = getSelectedRepo();
        if (repo == null) {
            publish(new Snapshot(Status.NO_REPO, null, null, null, null, null, null, null, 0,
                    List.of(), Map.of(), 0, true, manual, "没有检测到 Git 仓库"));
            return;
        }

        String repoPath = repo.getRoot().getPath();
        String branch = getBranchName(repo);
        String compareBranch = getCompareBranchName(repo);
        if (compareBranch.isEmpty()) {
            publish(new Snapshot(Status.NO_BASE, repoPath, branch, null, null, repo.getCurrentRevision(),
                    null, null, 0, List.of(), Map.of(), 0, true, manual, "请选择要对比的分支"));
            return;
        }
        String base = resolveRef(repo, compareBranch);
        if (base == null) {
            publish(new Snapshot(Status.INVALID_BASE, repoPath, branch, compareBranch, null, repo.getCurrentRevision(),
                    null, null, 0, List.of(), Map.of(), 0, true, manual,
                    "对比分支 " + compareBranch + " 不存在或无法解析"));
            return;
        }

        Task.Backgroundable task = new Task.Backgroundable(myProject, "Base Diff: 计算变更…", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                Snapshot snapshot = compute(repo, branch, compareBranch, base, true, manual, indicator);
                ApplicationManager.getApplication().invokeLater(() -> {
                    if (myProject.isDisposed() || generation != myGeneration) {
                        return;
                    }
                    publish(snapshot);
                }, ModalityState.any());
            }
        };
        ProgressManager.getInstance().run(task);
    }

    private @NotNull Snapshot compute(@NotNull GitRepository repo,
                                      @NotNull String branch,
                                      @NotNull String compareBranch,
                                      @NotNull String base,
                                      boolean includeWorkingTree,
                                      boolean manual,
                                      @NotNull ProgressIndicator indicator) {
        String repoPath = repo.getRoot().getPath();
        // `GitRepository.getCurrentRevision()` may return a short hash; resolve the full hash so that
        // equality checks and commit counting against the persisted (full) base hash are reliable.
        String head = resolveRef(repo, "HEAD");
        if (head == null || head.isBlank()) {
            head = repo.getCurrentRevision();
        }
        if (head == null || head.isBlank()) {
            return new Snapshot(Status.EMPTY_REPO, repoPath, branch, compareBranch, base, null, null, null, 0,
                    List.of(), Map.of(), 0, includeWorkingTree, manual, "当前仓库还没有提交");
        }

        String target = includeWorkingTree ? "工作区" : shortHash(head);
        indicator.setText("正在计算 " + shortHash(base) + ".." + target + " 的变更…");
        Collection<Change> diff;
        try {
            diff = includeWorkingTree
                    ? GitChangeUtils.getDiffWithWorkingTree(repo, base, true)
                    : GitChangeUtils.getDiff(repo, base, head, false);
        } catch (Exception e) {
            diff = null;
        }
        if (diff == null) {
            return new Snapshot(Status.INVALID_BASE, repoPath, branch, compareBranch, base, head, null, null, 0,
                    List.of(), Map.of(), 0, includeWorkingTree, manual,
                    "对比分支 " + compareBranch + " 的提交 " + shortHash(base) + " 无法解析");
        }

        indicator.checkCanceled();
        List<Change> changes = new ArrayList<>();
        for (Change change : diff) {
            changes.add(includeWorkingTree ? normalizeWorkingTreeChange(change) : change);
        }
        if (includeWorkingTree) {
            appendUntracked(repo, changes);
        }
        changes.sort(Comparator.comparing(c -> getChangePath(c, repoPath)));

        indicator.setText("正在统计行数…");
        Map<String, LineStats> stats = includeWorkingTree
                ? computeNumstat(repo, base, null)
                : computeNumstat(repo, base, head);

        indicator.checkCanceled();
        int commits = head.equals(base) ? 0 : countCommits(repo, base, head);
        BaseInfo info = loadBaseInfo(repo, base);

        String message = changes.isEmpty()
                ? (includeWorkingTree
                        ? (base.equals(head) ? "对比分支就是当前 HEAD，工作区也没有未提交改动" : "对比分支与工作区之间没有文件变更")
                        : (base.equals(head) ? "对比分支就是当前 HEAD，没有新的变更" : "对比分支与 HEAD 之间没有文件变更"))
                : null;
        return new Snapshot(Status.READY, repoPath, branch, compareBranch, base, head,
                info.subject, info.author, info.time, changes, stats, commits, includeWorkingTree, manual, message);
    }

    private void publish(@NotNull Snapshot snapshot) {
        mySnapshot = snapshot;
        if (!myProject.isDisposed()) {
            myProject.getMessageBus().syncPublisher(TOPIC).snapshotChanged(snapshot);
        }
    }

    // ---------------------------------------------------------------- helpers

    private static final class BaseInfo {
        final String subject;
        final String author;
        final long time;

        BaseInfo(@Nullable String subject, @Nullable String author, long time) {
            this.subject = subject;
            this.author = author;
            this.time = time;
        }
    }

    private @NotNull BaseInfo loadBaseInfo(@NotNull GitRepository repo, @NotNull String base) {
        try {
            List<? extends VcsCommitMetadata> metadata =
                    GitHistoryUtils.collectCommitsMetadata(myProject, repo.getRoot(), "--max-count=1", base);
            if (metadata != null && !metadata.isEmpty()) {
                VcsCommitMetadata md = metadata.get(0);
                String author = md.getAuthor() == null ? null : md.getAuthor().getName();
                return new BaseInfo(md.getSubject(), author, md.getCommitTime());
            }
        } catch (VcsException ignored) {
            // Metadata is only icing on the cake; the diff itself is still valid.
        }
        return new BaseInfo(null, null, 0);
    }

    private int countCommits(@NotNull GitRepository repo, @NotNull String base, @NotNull String head) {
        try {
            String count = GitHistoryUtils.getNumberOfCommitsBetween(repo, base, head);
            if (count == null) {
                return 0;
            }
            count = count.trim();
            return count.isEmpty() ? 0 : Integer.parseInt(count);
        } catch (Exception ignored) {
            return 0;
        }
    }

    /**
     * Some Git4Idea overloads build the Change as "working tree -> base". The diff viewer always
     * expects before=base and after=working tree, so flip the revisions when necessary.
     */
    private static @NotNull Change normalizeWorkingTreeChange(@NotNull Change change) {
        if (change.getBeforeRevision() instanceof CurrentContentRevision && change.getAfterRevision() != null) {
            return new Change(change.getAfterRevision(), change.getBeforeRevision(), change.getFileStatus());
        }
        return change;
    }

    /**
     * {@code git diff} never reports untracked files, yet they are part of "uncommitted changes".
     * Append them as added files so the working-tree view is complete. Ignored files stay ignored.
     */
    private void appendUntracked(@NotNull GitRepository repo, @NotNull List<Change> changes) {
        Set<String> seen = new HashSet<>();
        for (Change change : changes) {
            String path = getChangePath(change, repo.getRoot().getPath());
            seen.add(path);
        }
        try {
            GitLineHandler handler = new GitLineHandler(myProject, repo.getRoot(), GitCommand.LS_FILES);
            handler.addParameters("--others", "--exclude-standard");
            GitCommandResult result = Git.getInstance().runCommand(handler);
            if (!result.success()) {
                return;
            }
            for (String line : result.getOutput()) {
                String relative = line.trim();
                if (relative.isEmpty() || seen.contains(relative)) {
                    continue;
                }
                File file = new File(repo.getRoot().getPath(), relative);
                if (!file.isFile()) {
                    continue;
                }
                FilePath path = VcsUtil.getFilePath(file.getPath(), false);
                changes.add(new Change(null, new CurrentContentRevision(path)));
                seen.add(relative);
            }
        } catch (Exception ignored) {
            // Untracked files are an optional enhancement; tracked changes remain usable.
        }
    }

    private @NotNull Map<String, LineStats> computeNumstat(@NotNull GitRepository repo,
                                                          @NotNull String base,
                                                          @Nullable String head) {
        Map<String, LineStats> result = new HashMap<>();
        try {
            GitLineHandler handler = new GitLineHandler(myProject, repo.getRoot(), GitCommand.DIFF);
            if (head == null) {
                handler.addParameters("--numstat", "-M", base);
            } else {
                handler.addParameters("--numstat", "-M", base, head);
            }
            GitCommandResult cmd = Git.getInstance().runCommand(handler);
            if (!cmd.success()) {
                return result;
            }
            for (String line : cmd.getOutput()) {
                String[] parts = line.split("\t");
                if (parts.length < 3) {
                    continue;
                }
                int added = parseCount(parts[0]);
                int deleted = parseCount(parts[1]);
                String path = normalizeNumstatPath(parts[2]);
                result.put(path, new LineStats(added, deleted));
            }
        } catch (Exception ignored) {
            // Line stats are optional; the change list is what matters.
        }
        return result;
    }

    private static int parseCount(@NotNull String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static @NotNull String normalizeNumstatPath(@NotNull String path) {
        // Renames may be rendered as "old => new" or "dir/{old => new}/file".
        String normalized = path.replaceAll("\\{([^{}]*) => ([^{}]*)}", "$2");
        int arrow = normalized.indexOf(" => ");
        if (arrow >= 0) {
            normalized = normalized.substring(arrow + 4);
        }
        return normalized;
    }

    public static @NotNull String getChangePath(@NotNull Change change, @NotNull String repoRootPath) {
        ContentRevision revision = change.getAfterRevision() != null
                ? change.getAfterRevision()
                : change.getBeforeRevision();
        if (revision == null) {
            return "";
        }
        String absolute = revision.getFile().getPath();
        String relative = FileUtil.getRelativePath(repoRootPath, absolute, '/');
        return relative == null ? absolute : relative;
    }

    public static @NotNull String statusLetter(@Nullable FileStatus status) {
        if (status == null) {
            return "?";
        }
        if (status == FileStatus.ADDED) {
            return "A";
        }
        if (status == FileStatus.DELETED) {
            return "D";
        }
        if (status == FileStatus.MODIFIED) {
            return "M";
        }
        if (status == FileStatus.MERGED_WITH_CONFLICTS) {
            return "C";
        }
        String id = status.getId();
        return id == null || id.isEmpty() ? "M" : id.substring(0, 1);
    }

    public static @NotNull String shortHash(@Nullable String hash) {
        if (hash == null || hash.isEmpty()) {
            return "";
        }
        return hash.length() <= 7 ? hash : hash.substring(0, 7);
    }

    // ---------------------------------------------------------------- references

    public @Nullable String resolveRef(@NotNull GitRepository repo, @NotNull String ref) {
        try {
            GitRevisionNumber number = GitChangeUtils.resolveReference(myProject, repo.getRoot(), ref);
            return number == null ? null : number.asString();
        } catch (VcsException e) {
            return null;
        }
    }

    public @Nullable String resolveMergeBase(@NotNull GitRepository repo, @NotNull String otherRef) {
        try {
            GitRevisionNumber number = GitHistoryUtils.getMergeBase(myProject, repo.getRoot(), otherRef, "HEAD");
            return number == null ? null : number.asString();
        } catch (VcsException e) {
            return null;
        }
    }

    public @Nullable String findDefaultBranch(@NotNull GitRepository repo) {
        for (String candidate : List.of("main", "develop", "master", "origin/main", "origin/develop", "origin/master")) {
            if (repo.getBranches().findBranchByName(candidate) != null) {
                return candidate;
            }
        }
        return null;
    }

    public @NotNull Map<String, String> getKnownBases(@NotNull GitRepository repo) {
        return myState.getKnownBases(repo.getRoot().getPath());
    }

    @Override
    public void dispose() {
        myAlarm.cancelAllRequests();
    }
}
