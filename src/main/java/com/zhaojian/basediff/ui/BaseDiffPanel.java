package com.zhaojian.basediff.ui;

import com.intellij.diff.DiffDialogHints;
import com.intellij.diff.DiffManager;
import com.intellij.diff.chains.DiffRequestProducer;
import com.intellij.diff.chains.DiffRequestProducerException;
import com.intellij.diff.chains.SimpleDiffRequestChain;
import com.intellij.diff.contents.DiffContent;
import com.intellij.diff.contents.DocumentContent;
import com.intellij.diff.requests.ContentDiffRequest;
import com.intellij.diff.requests.DiffRequest;
import com.intellij.diff.requests.SimpleDiffRequest;
import com.intellij.diff.DiffContentFactory;
import com.intellij.diff.util.DiffUserDataKeys;
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory;
import com.intellij.diff.tools.combined.BlockBounds;
import com.intellij.diff.tools.combined.CombinedBlockId;
import com.intellij.diff.tools.combined.CombinedBlockProducer;
import com.intellij.diff.tools.combined.CombinedCollapsibleDiffBlock;
import com.intellij.diff.tools.combined.CombinedDiffBlock;
import com.intellij.diff.tools.combined.CombinedDiffBlockListener;
import com.intellij.diff.tools.combined.CombinedDiffBlocksPanel;
import com.intellij.diff.tools.combined.CombinedDiffComponentProcessor;
import com.intellij.diff.tools.combined.CombinedDiffViewer;
import com.intellij.diff.tools.combined.CombinedPathBlockId;
import com.intellij.diff.util.DiffUserDataKeysEx;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.UserDataHolder;
import com.intellij.openapi.util.UserDataHolderBase;
import com.intellij.lang.Language;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.fileTypes.FileTypeManager;
import com.intellij.openapi.fileTypes.LanguageFileType;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.actionSystem.ActionGroup;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.EditorGutter;
import com.intellij.openapi.editor.TextAnnotationGutterProvider;
import com.intellij.openapi.editor.ex.EditorPopupHandler;
import com.intellij.openapi.editor.impl.ContextMenuPopupHandler;
import com.intellij.openapi.editor.impl.EditorComponentImpl;
import com.intellij.openapi.editor.impl.EditorImpl;
import com.intellij.openapi.editor.LogicalPosition;
import com.intellij.openapi.editor.VisualPosition;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.editor.event.EditorMouseEvent;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.openapi.vfs.newvfs.BulkFileListener;
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent;
import com.intellij.openapi.vfs.newvfs.events.VFileCreateEvent;
import com.intellij.openapi.vfs.newvfs.events.VFileDeleteEvent;
import com.intellij.openapi.vfs.newvfs.events.VFileEvent;
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.annotate.FileAnnotation;
import com.intellij.openapi.vcs.annotate.LineAnnotationAspect;
import com.intellij.openapi.vcs.changes.ContentRevision;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vcs.changes.actions.diff.ChangeDiffRequestProducer;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.JBColor;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextField;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.openapi.wm.ex.ToolWindowManagerListener;
import com.intellij.util.Alarm;
import com.intellij.util.ui.JBUI;
import com.intellij.openapi.vcs.changes.actions.diff.CombinedDiffManagerImpl;
import com.zhaojian.basediff.BaseDiffService;
import git4idea.annotate.GitAnnotationProvider;
import git4idea.repo.GitRepository;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenuItem;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.MenuSelectionManager;
import javax.swing.text.JTextComponent;
import javax.swing.event.DocumentEvent;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.FlowLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.awt.KeyEventDispatcher;
import java.awt.event.InputEvent;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.AWTEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.Window;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Main tool window UI.
 *
 * <p>Everything except the header, the banner, the file drawer and the empty states is delegated
 * to the platform: the only diff surface is the embedded {@link CombinedDiffViewer}, and double
 * clicking a file opens the standard diff window through {@link DiffManager}.
 */
public final class BaseDiffPanel extends JPanel implements Disposable {

    private static final Logger LOG = Logger.getInstance(BaseDiffPanel.class);

    private static final String CARD_PLACEHOLDER = "placeholder";
    private static final String CARD_COMBINED = "combined";

    private final Project myProject;
    private final BaseDiffService myService;

    private final JButton myBaseBranchButton;
    private final JButton myTargetBranchButton;
    private final JCheckBoxMenuItem mySnapshotCheck;
    private final JButton myMoreButton;
    private final JButton myDrawerButton;
    private final JButton myDrawerPinButton;
    private final JBLabel myDrawerTitle;
    private final JBLabel myDrawerEmptyLabel;
    private final JPanel myFileDrawer;
    private final Alarm myDrawerAlarm;
    private final Alarm myPositionAlarm;
    private final Alarm myCollapseAlarm;
    private JComponent myOverlayBody;
    private boolean myDrawerExpanded;
    private boolean myDrawerPinned;
    private int myDrawerWidth;
    private int myDrawerDragStartX;
    private int myDrawerDragStartWidth;
    private boolean myDrawerDragging;
    private Window myRootWindow;
    private final java.awt.event.WindowStateListener myWindowStateListener = event -> {
        if ((event.getNewState() & java.awt.Frame.ICONIFIED) != 0) {
            collapseDrawerForHide();
        }
    };
    private final JButton myAllFilesButton;
    private final JPanel myBanner;
    private final JBLabel myBannerLabel;
    private final JButton myUpdateButton;
    private final JBTextField myFilterField;
    private final JTree myTree;
    private final JPanel myDiffHolder;
    private final CardLayout myDiffCards;
    private final JBLabel myPlaceholder;

    private final Alarm myEditableAlarm;
    private final Alarm myFilterAlarm;
    private final Alarm myLiveAlarm;
    private final Alarm myMirrorAlarm;
    private final Alarm myStatusAlarm;
    private final Alarm myCombinedScrollAlarm;
    private volatile Document myMirrorDocument;
    private volatile VirtualFile myMirrorFile;
    /** True while we copy a diff edit into the real file document, to stop the feedback loop. */
    private volatile boolean myMirroringToEditor;
    private String myTransientStatus;
    private long myTransientStatusUntil;
    /** Per-document undo/redo for the in-memory editable diff documents. */
    private final Set<Document> myEditableDocuments = new HashSet<>();
    private final Map<Document, VirtualFile> myEditableFiles = new HashMap<>();
    private final Map<Document, java.util.Deque<UndoEdit>> myUndoStacks = new HashMap<>();
    private final Map<Document, java.util.Deque<UndoEdit>> myRedoStacks = new HashMap<>();
    private boolean myApplyingUndo;
    private final KeyEventDispatcher myUndoKeyDispatcher = this::onUndoKey;
    private static final int MAX_UNDO_EDITS = 200;
    /** Mouse back/forward within the tool window replay the visited-file history. */
    private final List<String> myNavHistory = new ArrayList<>();
    private int myNavIndex = -1;
    private boolean myReplayingNav;
    private final Set<Integer> myLoggedNavButtons = new HashSet<>();
    private final AWTEventListener myMouseNavListener = this::onGlobalMouse;
    private final KeyEventDispatcher myEscKeyDispatcher = this::onEscKey;
    /** Set while we push an external file change into an editable diff document, to avoid writing it back. */
    private volatile boolean mySuppressEditableSave;
    private final Map<VirtualFile, Document> myPendingEdits = new ConcurrentHashMap<>();
    private List<ChangeItem> myAllItems = List.of();
    private List<ChangeItem> myFilteredItems = List.of();
    /** Paths currently present in the diff; live updates only listen for these files. */
    private volatile Set<String> myChangedPaths = Set.of();
    private BaseDiffService.Snapshot mySnapshot;
    private CombinedDiffComponentProcessor myCombinedProcessor;
    private String myCombinedSignature;
    /**
     * Target scroll offset while a rebuild is still settling. A second refresh can arrive before
     * the first restore runs; reading the live scrollbar then would see 0 and jump to the top.
     */
    private int myCombinedScrollTarget = -1;
    /** Last file shown in the continuous view; used to recover when a rebuild loses the offset. */
    private String myCombinedAnchorPath;
    /** True while setBlocks/recovery is moving the scrollbar programmatically. */
    private boolean myRestoringCombinedScroll;
    /** Consecutive checks where the restored offset has stayed correct. */
    private int myScrollStableAttempts;
    /** Ignore programmatic 0-resets while the layout is still settling. */
    private long myScrollGuardUntil;

    // ---- inline Git blame columns (date / author) shown in the middle gutter of side-by-side blocks
    private final Map<String, FileAnnotation> myBlameAnnotations = new HashMap<>();
    private final Set<String> myBlameLoading = new HashSet<>();
    private final Set<String> myBlameFailed = new HashSet<>();
    private final Map<Editor, BlameAttachment> myBlameProviders = new LinkedHashMap<>();
    private final Map<String, BlameSource> myBlameBase = new HashMap<>();
    private final Map<String, BlameSource> myBlameTarget = new HashMap<>();
    private final Map<Editor, ContextMenuPopupHandler> myBlamePopupHandlers = new HashMap<>();
    private final Set<String> myBlamePopupFailureClasses = new HashSet<>();
    private final Timer myBlameTimer;
    /** Per diff editor: logical line + sub-line offset, preserved when git content reloads. */
    private static final class InnerAnchor {
        final int line;
        final int deltaY;

        InnerAnchor(int line, int deltaY) {
            this.line = line;
            this.deltaY = deltaY;
        }
    }
    /** Cached scroll pane of the current combined viewer, used by restore/tracking. */
    private JScrollPane myCombinedPane;
    private final Map<Editor, String> myInnerEditorKeys = new java.util.IdentityHashMap<>();
    private final Map<String, InnerAnchor> myInnerAnchors = new HashMap<>();
    private final Set<String> myInnerPendingKeys = new LinkedHashSet<>();
    private final Map<String, Integer> myInnerRestoreAttempts = new HashMap<>();
    private final Map<String, Long> myInnerSuppressUntil = new HashMap<>();
    /** Files whose continuous-view block the user collapsed; persisted per repository. */
    private final Set<String> myCollapsedPaths = new LinkedHashSet<>();
    private final Set<CombinedDiffBlock<?>> myCollapseSeenBlocks =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private boolean myCollapsedStateLoaded;
    private boolean myBlameEnabled;
    private boolean mySuppressSelectionLoad;
    private boolean myDisposed;

    public BaseDiffPanel(@NotNull Project project) {
        super(new BorderLayout());
        var descriptor = PluginManagerCore.getPlugin(PluginId.getId("com.zhaojian.basediff"));
        LOG.info("Base Diff: panel created, pluginVersion="
                + (descriptor == null ? "unknown" : descriptor.getVersion()) + ", project=" + project.getName());
        myProject = project;
        myService = project.getService(BaseDiffService.class);
        myEditableAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        myFilterAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        myLiveAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        myDrawerAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        myPositionAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        myCollapseAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        myBlameEnabled = myService.isShowBlame();
        myBlameTimer = new Timer(700, e -> scanBlameEditors());
        myBlameTimer.setRepeats(true);
        myMirrorAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        myStatusAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        myCombinedScrollAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);
        // Always open collapsed: restoring the expanded drawer caused a visible flash every time
        // the tool window was shown or restored from minimize.
        myDrawerExpanded = false;
        myDrawerPinned = myService.isFileDrawerPinned();
        myDrawerWidth = myService.getFileDrawerWidth();

        myDrawerButton = new JButton();
        myDrawerButton.setToolTipText("展开/收起变更文件列表（Alt+B）");
        myDrawerPinButton = new JButton();
        myDrawerTitle = new JBLabel();
        myDrawerEmptyLabel = new JBLabel("当前没有变更文件");

        myBaseBranchButton = createBranchButton("基准分支");
        myTargetBranchButton = createBranchButton("目标分支");
        mySnapshotCheck = new JCheckBoxMenuItem("快照模式");
        mySnapshotCheck.setToolTipText("勾选后不自动刷新，只有点击「刷新」才更新");
        myMoreButton = new JButton("⋯");
        myMoreButton.setToolTipText("更多操作");
        myAllFilesButton = new JButton("重新加载");
        myAllFilesButton.setToolTipText("从第一个文件重新加载连续滚动视图");
        myAllFilesButton.setEnabled(false);
        myBanner = new JPanel(new BorderLayout());
        myBannerLabel = new JBLabel();
        myUpdateButton = new JButton("刷新到最新");

        myFilterField = new JBTextField();
        myFilterField.getEmptyText().setText("按路径过滤…");

        myTree = new JTree(new DefaultTreeModel(new DefaultMutableTreeNode()));
        myTree.setRootVisible(false);
        myTree.setShowsRootHandles(true);
        myTree.setCellRenderer(new ChangeTreeRenderer());
        myTree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        myFileDrawer = createFileDrawer();

        myDiffCards = new CardLayout();
        myDiffHolder = new JPanel(myDiffCards);
        myPlaceholder = new JBLabel();
        myPlaceholder.setHorizontalAlignment(SwingConstants.CENTER);
        myPlaceholder.setVerticalAlignment(SwingConstants.CENTER);
        myDiffHolder.add(myPlaceholder, CARD_PLACEHOLDER);
        myFileDrawer.setVisible(myDrawerExpanded);
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentShown(java.awt.event.ComponentEvent event) {
                collapseDrawerForHide();
                installRootWindowListener();
            }

            @Override
            public void componentHidden(java.awt.event.ComponentEvent event) {
                collapseDrawerForHide();
            }
        });
        add(createTopBar(), BorderLayout.NORTH);
        JPanel body = new JPanel(new BorderLayout());
        myOverlayBody = createOverlayBody();
        body.add(myOverlayBody, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);
        updateDrawerUi();

        installListeners();
        Toolkit.getDefaultToolkit().addAWTEventListener(myMouseNavListener, AWTEvent.MOUSE_EVENT_MASK);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(myUndoKeyDispatcher);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(myEscKeyDispatcher);
        myService.requestRefresh(true);
    }

    // ---------------------------------------------------------------- layout

    private @NotNull JComponent createTopBar() {
        JPanel bar = new JPanel(new BorderLayout(8, 0));
        bar.setBorder(JBUI.Borders.empty(2, 4));
        bar.setOpaque(false);

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        left.setOpaque(false);
        left.add(myDrawerButton);
        left.add(myBaseBranchButton);
        left.add(myTargetBranchButton);

        JPanel center = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        center.setOpaque(false);
        myBannerLabel.setForeground(JBColor.GRAY);
        center.add(myBannerLabel);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        right.setOpaque(false);
        right.add(myAllFilesButton);
        right.add(myMoreButton);

        bar.add(left, BorderLayout.WEST);
        bar.add(center, BorderLayout.CENTER);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private static @NotNull JButton createBranchButton(@NotNull String tooltip) {
        JButton button = new JButton("—  ▾");
        button.setToolTipText(tooltip);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setPreferredSize(new java.awt.Dimension(JBUI.scale(320), button.getPreferredSize().height));
        return button;
    }

    private @NotNull JComponent createBannerPanel() {
        return myBanner;
    }

    private @NotNull JPanel createFileDrawer() {
        JPanel header = new JPanel(new BorderLayout(6, 0));
        header.setOpaque(false);
        header.setBorder(JBUI.Borders.empty(4, 8));
        myDrawerTitle.setForeground(JBColor.GRAY);
        header.add(myDrawerTitle, BorderLayout.WEST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        actions.setOpaque(false);
        myDrawerPinButton.setToolTipText("钉住后选择文件不自动收起");
        myDrawerPinButton.addActionListener(e -> toggleDrawerPin());
        JButton close = new JButton("×");
        close.setToolTipText("收起文件列表");
        close.addActionListener(e -> setFileDrawerExpanded(false, true));
        actions.add(myDrawerPinButton);
        actions.add(close);
        header.add(actions, BorderLayout.EAST);

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        JPanel filterRow = new JPanel(new BorderLayout(4, 0));
        filterRow.setOpaque(false);
        filterRow.add(myFilterField, BorderLayout.CENTER);
        JButton locate = new JButton("定位");
        locate.setToolTipText("在文件树中定位当前 diff 显示的文件");
        locate.setMargin(JBUI.insets(2, 6));
        locate.addActionListener(e -> locateCurrentFileInTree());
        filterRow.add(locate, BorderLayout.EAST);
        body.add(filterRow, BorderLayout.NORTH);
        body.add(new JBScrollPane(myTree), BorderLayout.CENTER);
        myDrawerEmptyLabel.setHorizontalAlignment(SwingConstants.CENTER);
        myDrawerEmptyLabel.setForeground(JBColor.GRAY);
        myDrawerEmptyLabel.setVisible(false);
        body.add(myDrawerEmptyLabel, BorderLayout.SOUTH);

        JPanel handle = new JPanel();
        handle.setOpaque(false);
        handle.setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
        handle.setPreferredSize(new Dimension(6, 0));
        installDrawerResize(handle);

        JPanel drawer = new JPanel(new BorderLayout());
        drawer.setOpaque(true);
        drawer.setBackground(JBColor.background());
        drawer.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, JBColor.border()));
        drawer.add(header, BorderLayout.NORTH);
        drawer.add(body, BorderLayout.CENTER);
        drawer.add(handle, BorderLayout.EAST);
        drawer.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                myDrawerAlarm.cancelAllRequests();
            }

            @Override
            public void mouseExited(MouseEvent event) {
                scheduleDrawerMouseOutCollapse();
            }
        });
        return drawer;
    }

    private void installDrawerResize(@NotNull JPanel handle) {
        handle.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                myDrawerDragging = true;
                myDrawerAlarm.cancelAllRequests();
                myDrawerDragStartX = event.getXOnScreen();
                myDrawerDragStartWidth = myDrawerWidth;
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                myDrawerDragging = false;
                myService.setFileDrawerWidth(myDrawerWidth);
            }
        });
        handle.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent event) {
                int max = myOverlayBody == null ? 900 : Math.max(240, Math.min(myOverlayBody.getWidth() - 320, 900));
                myDrawerWidth = Math.max(240, Math.min(max, myDrawerDragStartWidth + event.getXOnScreen() - myDrawerDragStartX));
                if (myOverlayBody != null) {
                    myOverlayBody.revalidate();
                    myOverlayBody.repaint();
                }
            }
        });
    }

    private @NotNull JComponent createOverlayBody() {
        DrawerOverlay overlay = new DrawerOverlay();
        overlay.setOpaque(false);
        overlay.add(myDiffHolder, JLayeredPane.DEFAULT_LAYER);
        overlay.add(myFileDrawer, JLayeredPane.PALETTE_LAYER);
        return overlay;
    }

    private final class DrawerOverlay extends JLayeredPane {
        @Override
        public void doLayout() {
            int width = getWidth();
            int height = getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            int max = Math.max(240, Math.min(width - 320, 900));
            int drawerWidth = Math.max(240, Math.min(myDrawerWidth, max));
            boolean split = myDrawerExpanded && myDrawerPinned;
            myDiffHolder.setBounds(split ? drawerWidth : 0, 0, split ? width - drawerWidth : width, height);
            myFileDrawer.setBounds(0, 0, drawerWidth, height);
        }
    }

    private void toggleFileDrawer() {
        LOG.info("Base Diff: toggling file drawer (expanded=" + myDrawerExpanded
                + ", pinned=" + myDrawerPinned + ", width=" + myDrawerWidth + ")");
        setFileDrawerExpanded(!myDrawerExpanded, true, true);
    }

    private void setFileDrawerExpanded(boolean expanded, boolean persist) {
        setFileDrawerExpanded(expanded, persist, true);
    }

    private void setFileDrawerExpanded(boolean expanded, boolean persist, boolean moveFocus) {
        myDrawerExpanded = expanded;
        if (persist) {
            myService.setFileDrawerExpanded(expanded);
        }
        if (expanded) {
            myDrawerAlarm.cancelAllRequests();
        }
        myFileDrawer.setVisible(expanded);
        if (myOverlayBody != null) {
            myOverlayBody.revalidate();
            myOverlayBody.repaint();
        }
        updateDrawerUi();
        if (moveFocus) {
            if (expanded) {
                myFilterField.requestFocusInWindow();
            } else {
                focusDiffEditor();
            }
        }
    }

    private void toggleDrawerPin() {
        if (myDrawerPinned) {
            // Explicitly unpinning closes the drawer and restores full width.
            myDrawerPinned = false;
            myService.setFileDrawerPinned(false);
            myDrawerAlarm.cancelAllRequests();
            setFileDrawerExpanded(false, true, true);
        } else {
            myDrawerPinned = true;
            myService.setFileDrawerPinned(true);
            myDrawerAlarm.cancelAllRequests();
            if (!myDrawerExpanded) {
                setFileDrawerExpanded(true, true, true);
            } else {
                if (myOverlayBody != null) {
                    myOverlayBody.revalidate();
                    myOverlayBody.repaint();
                }
                updateDrawerUi();
            }
        }
    }

    private void updateDrawerUi() {
        if (myDrawerButton == null) {
            return;
        }
        int count = myAllItems.size();
        myDrawerButton.setText((myDrawerExpanded ? "文件 ▾" : "文件 ▸")
                + (count > 0 ? " " + count : ""));
        myDrawerButton.setToolTipText((myDrawerExpanded ? "收起" : "展开")
                + "变更文件列表（Alt+B）");
        myDrawerTitle.setText("变更文件 (" + count + ")");
        myDrawerEmptyLabel.setVisible(count == 0);
        myDrawerPinButton.setText(myDrawerPinned ? "已钉住" : "钉住");
        myDrawerPinButton.setToolTipText(myDrawerPinned
                ? "已钉住：收起抽屉才会取消分栏；点此按钮取消钉住并收起"
                : "钉住：分栏常驻，不随鼠标移出收起");
    }

    private boolean isFocusInsideDrawer() {
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        return focus != null && SwingUtilities.isDescendingFrom(focus, myFileDrawer);
    }

    private boolean isTextInputFocusedInDrawer() {
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        return focus instanceof JTextComponent && SwingUtilities.isDescendingFrom(focus, myFileDrawer);
    }

    private void focusDiffEditor() {
        for (Editor editor : EditorFactory.getInstance().getAllEditors()) {
            Component component = editor.getContentComponent();
            if (component != null && SwingUtilities.isDescendingFrom(component, myDiffHolder)) {
                editor.getContentComponent().requestFocusInWindow();
                return;
            }
        }
        myDiffHolder.requestFocusInWindow();
    }

    private void scheduleDrawerMouseOutCollapse() {
        if (!myDrawerExpanded || myDrawerPinned || myDrawerDragging || myDisposed) {
            return;
        }
        if (isTextInputFocusedInDrawer()) {
            return;
        }
        myDrawerAlarm.cancelAllRequests();
        myDrawerAlarm.addRequest(() -> {
            if (!myDisposed && !myDrawerPinned && !myDrawerDragging && myDrawerExpanded
                    && !isTextInputFocusedInDrawer()) {
                setFileDrawerExpanded(false, true, true);
            }
        }, 300);
    }

    private void showTransientStatus(@NotNull String text) {
        myTransientStatus = text;
        myTransientStatusUntil = System.currentTimeMillis() + 2500;
        myBannerLabel.setText(text);
        myStatusAlarm.cancelAllRequests();
        myStatusAlarm.addRequest(() -> {
            myTransientStatus = null;
            myTransientStatusUntil = 0;
            if (!myDisposed && mySnapshot != null) {
                updateBanner(mySnapshot);
            }
        }, 2500);
    }

    private void collapseDrawerForHide() {
        if (!myDrawerPinned && myDrawerExpanded) {
            setFileDrawerExpanded(false, true, false);
        }
    }

    private void installRootWindowListener() {
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window == null || window == myRootWindow) {
            return;
        }
        if (myRootWindow != null) {
            myRootWindow.removeWindowStateListener(myWindowStateListener);
        }
        myRootWindow = window;
        window.addWindowStateListener(myWindowStateListener);
    }

    // ---------------------------------------------------------------- listeners

    private void installListeners() {
        myDrawerButton.addActionListener(e -> toggleFileDrawer());
        registerKeyboardAction(e -> toggleFileDrawer(),
                KeyStroke.getKeyStroke(KeyEvent.VK_B, InputEvent.ALT_DOWN_MASK),
                JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        myBaseBranchButton.addActionListener(e -> chooseBranch(true));
        myTargetBranchButton.addActionListener(e -> chooseBranch(false));
        myUpdateButton.addActionListener(e -> myService.requestRefresh(true));
        mySnapshotCheck.addActionListener(e -> {
            myService.setSnapshotMode(mySnapshotCheck.isSelected());
            if (!mySnapshotCheck.isSelected()) {
                myService.requestRefresh(true);
            }
        });
        myAllFilesButton.addActionListener(e -> reloadCombinedFromFirst());
        myMoreButton.addActionListener(e -> {
            JPopupMenu moreMenu = new JPopupMenu();
            moreMenu.add(mySnapshotCheck);
            moreMenu.addSeparator();
            JMenuItem refreshItem = new JMenuItem("刷新");
            refreshItem.addActionListener(a -> myService.requestRefresh(true));
            moreMenu.add(refreshItem);

            // The repository selector only matters for multi-root projects; keep the normal top bar
            // focused on branches and expose repo switching here when it is actually needed.
            List<GitRepository> repos = myService.getRepositories();
            if (repos.size() > 1) {
                moreMenu.addSeparator();
                GitRepository selected = myService.getSelectedRepo();
                for (GitRepository repo : repos) {
                    JRadioButtonMenuItem item = new JRadioButtonMenuItem(
                            repo.getRoot().getName() + " (" + myService.getBranchName(repo) + ")",
                            selected != null && selected.getRoot().getPath().equals(repo.getRoot().getPath()));
                    item.addActionListener(a -> {
                        myService.selectRepo(repo.getRoot().getPath());
                        myService.requestRefresh(true);
                    });
                    moreMenu.add(item);
                }
            }
            moreMenu.show(myMoreButton, 0, myMoreButton.getHeight());
        });
        myFilterField.getDocument().addDocumentListener(new DocumentAdapter() {
            @Override
            protected void textChanged(@NotNull DocumentEvent event) {
                myFilterAlarm.cancelAllRequests();
                myFilterAlarm.addRequest(() -> applyFilter(getSelectedPath()), 150);
            }
        });
        myTree.addTreeSelectionListener(e -> {
            if (mySuppressSelectionLoad) {
                return;
            }
            ChangeItem item = getSelectedItem();
            if (item != null) {
                scrollToFileInCombined(item.relPath);
            }
        });
        myTree.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) {
                    openStandardDiffWindow();
                }
            }
        });
        myTree.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ENTER) {
                    ChangeItem item = getSelectedItem();
                    if (item != null) {
                        scrollToFileInCombined(item.relPath);
                    }
                }
            }
        });
        // Swing binds F2 to "start editing" on trees; this tree is not editable.
        myTree.unregisterKeyboardAction(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0));
        installFileNavigationShortcuts(myTree);
        installFileNavigationShortcuts(myFilterField);

        myProject.getMessageBus().connect(this).subscribe(ToolWindowManagerListener.TOPIC,
                new ToolWindowManagerListener() {
                    @Override
                    public void stateChanged(@NotNull ToolWindowManager manager,
                                             @Nullable com.intellij.openapi.wm.ToolWindow toolWindow,
                                             @NotNull ToolWindowManagerListener.ToolWindowManagerEventType type) {
                        if (toolWindow != null && "BaseDiff".equals(toolWindow.getId())
                                && (type == ToolWindowManagerListener.ToolWindowManagerEventType.HideToolWindow
                                || type == ToolWindowManagerListener.ToolWindowManagerEventType.ShowToolWindow)) {
                            collapseDrawerForHide();
                            persistPositionNow();
                        }
                    }
                });
        myProject.getMessageBus().connect(this).subscribe(BaseDiffService.TOPIC, snapshot -> {
            if (!myDisposed) {
                onSnapshot(snapshot);
            }
        });

        // Working-tree diffs must follow both saved VFS changes and unsaved editor documents.
        ApplicationManager.getApplication().getMessageBus().connect(this).subscribe(
                VirtualFileManager.VFS_CHANGES, new BulkFileListener() {
                    @Override
                    public void after(@NotNull List<? extends VFileEvent> events) {
                        if (!myService.isIncludeWorkingTree()) {
                            return;
                        }
                        for (VFileEvent event : events) {
                            if (event instanceof VFileContentChangeEvent
                                    || event instanceof VFileCreateEvent
                                    || event instanceof VFileDeleteEvent
                                    || event instanceof VFileMoveEvent) {
                                if (isFileInSelectedRepo(event.getFile())) {
                                    scheduleLiveDiffUpdate();
                                    return;
                                }
                            }
                        }
                    }
                });
        EditorFactory.getInstance().getEventMulticaster().addDocumentListener(
                new DocumentListener() {
                    @Override
                    public void documentChanged(@NotNull com.intellij.openapi.editor.event.DocumentEvent event) {
                        if (myDisposed || mySuppressEditableSave || !myService.isIncludeWorkingTree()) {
                            return;
                        }
                        Document document = event.getDocument();
                        VirtualFile file = ApplicationManager.getApplication().runReadAction(
                                (com.intellij.openapi.util.Computable<VirtualFile>)
                                        () -> FileDocumentManager.getInstance().getFile(document));
                        if (file != null && isFileInSelectedRepo(file)) {
                            scheduleLiveDiffUpdate();
                        }
                    }
                }, this);
    }

    // ---------------------------------------------------------------- snapshot handling

    private void onSnapshot(@NotNull BaseDiffService.Snapshot snapshot) {
        LOG.info("Base Diff: snapshot status=" + snapshot.status + ", manual=" + snapshot.manual
                + ", repo=" + snapshot.repoPath + ", branch=" + snapshot.branch
                + ", base=" + snapshot.baseBranch + ", target=" + snapshot.targetBranch
                + ", changes=" + (snapshot.changes == null ? 0 : snapshot.changes.size()));
        mySnapshot = snapshot;
        updateHeader(snapshot);
        if (snapshot.status != BaseDiffService.Status.READY) {
            myBannerLabel.setText("");
        }

        String keepPath = getSelectedPath();

        if (snapshot.status == BaseDiffService.Status.READY) {
            List<ChangeItem> items = new ArrayList<>();
            Set<String> changedPaths = new HashSet<>();
            for (Change change : snapshot.changes) {
                String relative = BaseDiffService.getChangePath(change, snapshot.repoPath);
                items.add(new ChangeItem(change, relative, snapshot.stats.get(relative)));
                changedPaths.add(relative);
            }
            myChangedPaths = changedPaths;
            myAllItems = items;
            rebuildBlameSources(snapshot);
            String pendingFile = myService.consumePendingFilePath();
            if (pendingFile != null) {
                setFileDrawerExpanded(true, true, false);
            }
            if (pendingFile != null && !myFilterField.getText().isBlank()) {
                myFilterField.setText("");
            }
            // Create the single continuous view before any selection/filter logic runs, otherwise
            // selecting the first tree node starts a single-file diff load that later covers it.
            ensureCombinedView();
            applyFilter(keepPath);
            if (pendingFile != null) {
                selectLeafByPath(pendingFile);
            }
            if (pendingFile != null) {
                String targetFile = pendingFile;
                SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(
                        () -> scrollToFileInCombined(targetFile)));
            }
            if (myAllItems.isEmpty()) {
                clearDiff(snapshot.message == null ? "两个分支之间没有文件变更" : snapshot.message);
            }
            updateDrawerUi();
            updateBanner(snapshot);
            if (myCombinedProcessor != null) {
                String signature = combinedSignature(snapshot);
                if (snapshot.manual || !signature.equals(myCombinedSignature)) {
                    myCombinedSignature = signature;
                    refreshCombinedView();
                }
            }
        } else {
            myAllItems = List.of();
            myFilteredItems = List.of();
            myChangedPaths = Set.of();
            mySuppressSelectionLoad = true;
            try {
                myTree.setModel(new DefaultTreeModel(new DefaultMutableTreeNode()));
            } finally {
                mySuppressSelectionLoad = false;
            }
            clearDiff(messageFor(snapshot));
            updateDrawerUi();
            myBanner.setVisible(false);
        }
    }

    private void applyFilter(@Nullable String keepPath) {
        String query = myFilterField.getText().trim().toLowerCase(Locale.ROOT);
        List<ChangeItem> filtered = new ArrayList<>();
        for (ChangeItem item : myAllItems) {
            if (query.isEmpty() || item.relPath.toLowerCase(Locale.ROOT).contains(query)) {
                filtered.add(item);
            }
        }
        myFilteredItems = filtered;
        LOG.info("Base Diff: filter query='" + query + "', items=" + myAllItems.size()
                + ", matched=" + filtered.size() + ", keepPath=" + keepPath);

        mySuppressSelectionLoad = true;
        try {
            rebuildTree(keepPath);
        } finally {
            mySuppressSelectionLoad = false;
        }

        ChangeItem selected = getSelectedItem();
        if (selected == null && !myFilteredItems.isEmpty()) {
            selectFirstLeaf();
            selected = getSelectedItem();
        }

        if (selected != null) {
            // With the continuous view there is nothing single-file to load here; selecting a file
            // only scrolls the existing view. Filtering must never reset the reading position.
            if (myCombinedProcessor == null) {
                clearDiff("选择文件查看 diff");
            }
        } else if (myCombinedProcessor != null) {
            // Keep the continuous view visible while the filter temporarily matches nothing.
        } else {
            String filterText = myFilterField.getText().trim();
            if (myAllItems.isEmpty()) {
                clearDiff("");
            } else if (!filterText.isEmpty()) {
                clearDiff("没有匹配的文件");
            } else {
                clearDiff("选择左侧文件查看 diff");
            }
        }
    }

    private void rebuildTree(@Nullable String preservePath) {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode();

        // For very large change sets a directory tree means thousands of folder nodes and repeated
        // expansion. A flat list is dramatically cheaper to build and scrolls predictably.
        boolean flat = myFilteredItems.size() > 400;
        if (flat) {
            for (ChangeItem item : myFilteredItems) {
                root.add(new DefaultMutableTreeNode(new ChangeItem(item.change, item.relPath, item.stats, true)));
            }
        } else {
            Map<String, DefaultMutableTreeNode> folders = new HashMap<>();
            for (ChangeItem item : myFilteredItems) {
                DefaultMutableTreeNode parent = root;
                String dir = parentPath(item.relPath);
                if (!dir.isEmpty()) {
                    StringBuilder accumulated = new StringBuilder();
                    for (String segment : dir.split("/")) {
                        if (segment.isEmpty()) {
                            continue;
                        }
                        if (accumulated.length() > 0) {
                            accumulated.append('/');
                        }
                        accumulated.append(segment);
                        String key = accumulated.toString();
                        DefaultMutableTreeNode node = folders.get(key);
                        if (node == null) {
                            node = new DefaultMutableTreeNode(new DirNode(key, segment));
                            parent.add(node);
                            folders.put(key, node);
                        }
                        parent = node;
                    }
                }
                parent.add(new DefaultMutableTreeNode(item));
            }
        }

        myTree.setModel(new DefaultTreeModel(root));
        if (!flat) {
            // Ascending order is required: expanding a row reveals new rows to expand.
            for (int row = 0; row < myTree.getRowCount(); row++) {
                myTree.expandRow(row);
            }
        }
        if (preservePath != null) {
            selectLeafByPath(preservePath);
        }
        if (myTree.getSelectionCount() == 0 && !myFilteredItems.isEmpty()) {
            selectFirstLeaf();
        }
        LOG.info("Base Diff: tree rebuilt, rows=" + myTree.getRowCount()
                + ", flat=" + flat + ", selected=" + getSelectedPath());
    }

    private void updateHeader(@NotNull BaseDiffService.Snapshot snapshot) {
        boolean hasRepos = !myService.getRepositories().isEmpty();
        myBaseBranchButton.setEnabled(hasRepos);
        myTargetBranchButton.setEnabled(hasRepos);
        myAllFilesButton.setEnabled(snapshot.status == BaseDiffService.Status.READY && !snapshot.changes.isEmpty());
        myDrawerButton.setEnabled(snapshot.status == BaseDiffService.Status.READY);

        String baseBranch = snapshot.baseBranch == null || snapshot.baseBranch.isEmpty()
                ? "选择基准分支" : snapshot.baseBranch;
        String targetBranch = snapshot.targetBranch == null || snapshot.targetBranch.isEmpty()
                ? "当前分支" : snapshot.targetBranch;
        myBaseBranchButton.setText("基准 " + truncate(baseBranch, 28) + "  ▾");
        myTargetBranchButton.setText("目标 " + truncate(targetBranch, 28) + "  ▾");

        StringBuilder baseTip = new StringBuilder("基准分支：").append(baseBranch);
        if (snapshot.baseHash != null) {
            baseTip.append("\n最新提交：").append(snapshot.baseHash);
        }
        if (snapshot.baseAuthor != null) {
            baseTip.append("\n作者：").append(snapshot.baseAuthor);
        }
        if (snapshot.baseTime > 0) {
            baseTip.append("\n时间：").append(new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(snapshot.baseTime)));
        }
        baseTip.append("\n点击选择/搜索基准分支");
        myBaseBranchButton.setToolTipText(baseTip.toString());

        StringBuilder targetTip = new StringBuilder("目标分支：").append(targetBranch);
        if (snapshot.targetIsCurrent) {
            targetTip.append("\n当前工作区（含未提交改动），右侧可编辑并支持 >> 回退");
        } else {
            targetTip.append("\n目标分支最新提交，右侧只读");
        }
        targetTip.append("\n点击选择/搜索目标分支");
        myTargetBranchButton.setToolTipText(targetTip.toString());
    }

    private void updateBanner(@NotNull BaseDiffService.Snapshot snapshot) {
        if (myTransientStatus != null && System.currentTimeMillis() < myTransientStatusUntil) {
            myBannerLabel.setText(myTransientStatus);
            return;
        }
        String commits = snapshot.newCommits > 0 ? snapshot.newCommits + " 个提交" : "无新提交";
        // Branch names are already visible in the two dropdowns; keep the center label short so it
        // never gets clipped when the window is narrow.
        myBannerLabel.setText(snapshot.targetIsCurrent ? commits + " · 工作区" : commits + " · 分支对比");
        String target = snapshot.targetBranch == null ? "" : snapshot.targetBranch;
        myBannerLabel.setToolTipText("基准 " + (snapshot.baseBranch == null ? "" : snapshot.baseBranch)
                + " → 目标 " + target);
    }

    private @NotNull String messageFor(@NotNull BaseDiffService.Snapshot snapshot) {
        switch (snapshot.status) {
            case NO_REPO:
                return "没有检测到 Git 仓库。请先打开一个使用 Git 的项目。";
            case NO_BASE:
                return "还没有选择对比分支。<br>在顶部「基准」和「目标」下拉框中分别选择要对比的分支。";
            case EMPTY_REPO:
                return "当前仓库还没有提交。";
            case INVALID_BASE:
                return snapshot.message == null ? "基点无效。" : snapshot.message;
            default:
                return snapshot.message == null ? "" : snapshot.message;
        }
    }

    // ---------------------------------------------------------------- diff loading

    private boolean isFileInSelectedRepo(@Nullable VirtualFile file) {
        if (file == null || mySnapshot == null || mySnapshot.repoPath == null) {
            return false;
        }
        String path = file.getPath();
        String root = mySnapshot.repoPath;
        if (!path.equals(root) && !path.startsWith(root + "/")) {
            return false;
        }
        String relative = path.length() == root.length() ? "" : path.substring(root.length() + 1);
        // Do not require the file to be in the *previous* change list: an externally edited file
        // may just have become changed, and must still trigger a refresh.
        return !relative.startsWith(".git/");
    }

    private void scheduleLiveDiffUpdate() {
        if (myDisposed) {
            return;
        }
        myLiveAlarm.cancelAllRequests();
        LOG.info("Base Diff: scheduled live refresh (changedPaths=" + myChangedPaths.size() + ")");
        myLiveAlarm.addRequest(() -> {
            if (myDisposed) {
                return;
            }
            if (myCombinedProcessor != null) {
                refreshCombinedView();
            }
            myService.requestRefresh(false);
        }, 350);
    }

    private static void replaceMinimalRange(@NotNull Document document, @NotNull String updated) {
        String current = document.getText();
        if (current.equals(updated)) {
            return;
        }
        int max = Math.min(current.length(), updated.length());
        int prefix = 0;
        while (prefix < max && current.charAt(prefix) == updated.charAt(prefix)) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < max - prefix
                && current.charAt(current.length() - 1 - suffix) == updated.charAt(updated.length() - 1 - suffix)) {
            suffix++;
        }
        // Snap the changed range to line boundaries so the platform rediff keeps stable line anchors.
        while (prefix > 0 && current.charAt(prefix - 1) != '\n') {
            prefix--;
        }
        int currentEnd = current.length() - suffix;
        int updatedEnd = updated.length() - suffix;
        while (suffix > 0 && currentEnd < current.length() && current.charAt(currentEnd) != '\n') {
            suffix--;
            currentEnd++;
            updatedEnd++;
        }
        document.replaceString(prefix, currentEnd, updated.substring(prefix, updatedEnd));
    }

    private static final class UndoEdit {
        final int offset;
        final String oldText;
        final String newText;

        UndoEdit(int offset, @NotNull CharSequence oldText, @NotNull CharSequence newText) {
            this.offset = offset;
            this.oldText = oldText.toString();
            this.newText = newText.toString();
        }
    }

    private boolean onUndoKey(@NotNull KeyEvent event) {
        if (myDisposed || event.getID() != KeyEvent.KEY_PRESSED || event.getKeyCode() != KeyEvent.VK_Z) {
            return false;
        }
        int mask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        int modifiers = event.getModifiersEx();
        if ((modifiers & mask) == 0) {
            return false;
        }
        int allowed = mask | InputEvent.SHIFT_DOWN_MASK;
        if ((modifiers & ~allowed) != 0) {
            return false;
        }
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (focus == null) {
            return false;
        }
        Document document = focusedEditableDocument(focus);
        if (document == null) {
            return false;
        }
        boolean redo = (modifiers & InputEvent.SHIFT_DOWN_MASK) != 0;
        java.util.Deque<UndoEdit> from = redo ? myRedoStacks.get(document) : myUndoStacks.get(document);
        if (from == null || from.isEmpty()) {
            return false;
        }
        applyUndo(document, redo);
        return true;
    }

    private @Nullable Document focusedEditableDocument(@NotNull Component focus) {
        for (Document document : myEditableDocuments) {
            for (com.intellij.openapi.editor.Editor editor : EditorFactory.getInstance().getEditors(document, myProject)) {
                if (SwingUtilities.isDescendingFrom(focus, editor.getContentComponent())) {
                    return document;
                }
            }
        }
        return null;
    }

    private void recordUndo(@NotNull Document document,
                             @NotNull com.intellij.openapi.editor.event.DocumentEvent event) {
        if (myApplyingUndo || mySuppressEditableSave || myDisposed) {
            return;
        }
        java.util.Deque<UndoEdit> stack = myUndoStacks.computeIfAbsent(document, key -> new java.util.ArrayDeque<>());
        stack.addLast(new UndoEdit(event.getOffset(), event.getOldFragment(), event.getNewFragment()));
        while (stack.size() > MAX_UNDO_EDITS) {
            stack.removeFirst();
        }
        myRedoStacks.remove(document);
    }

    private void applyUndo(@NotNull Document document, boolean redo) {
        java.util.Deque<UndoEdit> from = redo ? myRedoStacks.get(document) : myUndoStacks.get(document);
        if (from == null || from.isEmpty()) {
            return;
        }
        java.util.Deque<UndoEdit> to = redo
                ? myUndoStacks.computeIfAbsent(document, key -> new java.util.ArrayDeque<>())
                : myRedoStacks.computeIfAbsent(document, key -> new java.util.ArrayDeque<>());
        UndoEdit edit = from.removeLast();
        myApplyingUndo = true;
        // Suppress the listeners while undoing, otherwise the live diff sync would immediately
        // overwrite the reverted document with the still-edited file content.
        mySuppressEditableSave = true;
        try {
            WriteCommandAction.runWriteCommandAction(myProject, () -> {
                if (redo) {
                    document.replaceString(edit.offset, edit.offset + edit.oldText.length(), edit.newText);
                } else {
                    document.replaceString(edit.offset, edit.offset + edit.newText.length(), edit.oldText);
                }
            });
        } finally {
            mySuppressEditableSave = false;
            myApplyingUndo = false;
        }
        to.addLast(edit);

        VirtualFile file = myEditableFiles.get(document);
        if (file != null) {
            myPendingEdits.put(file, document);
            scheduleEditorMirror(document, file);
            myEditableAlarm.cancelAllRequests();
            int delay = FileEditorManager.getInstance(myProject).isFileOpen(file) ? 900 : 300;
            myEditableAlarm.addRequest(this::flushEditableDocuments, delay);
        }
    }

    private void clearUndoHistory(@NotNull Document document) {
        myUndoStacks.remove(document);
        myRedoStacks.remove(document);
    }

    private void onGlobalMouse(@NotNull AWTEvent event) {
        if (myDisposed || !(event instanceof MouseEvent mouse) || mouse.getID() != MouseEvent.MOUSE_PRESSED) {
            return;
        }
        Component component = mouse.getComponent();
        boolean inside = false;
        while (component != null) {
            if (component == this) {
                inside = true;
                break;
            }
            component = component.getParent();
        }
        if (!inside) {
            return;
        }
        int button = mouse.getButton();
        if (button == MouseEvent.BUTTON1) {
            if (myDrawerExpanded && !myDrawerPinned
                    && SwingUtilities.isDescendingFrom(mouse.getComponent(), myDiffHolder)) {
                setFileDrawerExpanded(false, true, true);
            }
            return;
        }
        if (button == MouseEvent.NOBUTTON || button <= 3) {
            return;
        }
        if (myLoggedNavButtons.add(button)) {
            LOG.info("Base Diff: received navigation mouse button " + button);
        }
        // In the all-files continuous view there is no single selected file; navigation is disabled
        // here just like the Alt+Up/Down shortcuts.
        if (myCombinedProcessor != null) {
            mouse.consume();
            return;
        }
        if (button == 4 || button == 8) {
            mouse.consume();
            navigateHistory(-1);
        } else if (button == 5 || button == 9) {
            mouse.consume();
            navigateHistory(1);
        }
    }

    private boolean onEscKey(@NotNull KeyEvent event) {
        if (myDisposed || event.getID() != KeyEvent.KEY_PRESSED || event.getKeyCode() != KeyEvent.VK_ESCAPE
                || !myDrawerExpanded || myDrawerPinned) {
            return false;
        }
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        Window panelWindow = SwingUtilities.getWindowAncestor(this);
        Window focusWindow = focus == null ? null : SwingUtilities.getWindowAncestor(focus);
        if (focusWindow != null && focusWindow != panelWindow) {
            // Completion / popup / dialog: let it handle Escape itself.
            return false;
        }
        if (MenuSelectionManager.defaultManager().getSelectedPath().length > 0) {
            return false;
        }
        if (isFocusInsideDrawer() && focus instanceof JTextComponent && !myFilterField.getText().isEmpty()) {
            // First Escape clears the filter, a second one closes the drawer.
            myFilterField.setText("");
            return true;
        }
        setFileDrawerExpanded(false, true, true);
        return true;
    }

    private void installFileNavigationShortcuts(@NotNull JComponent component) {
        component.registerKeyboardAction(e -> navigateFileBy(-1),
                KeyStroke.getKeyStroke(KeyEvent.VK_UP, InputEvent.ALT_DOWN_MASK),
                JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        component.registerKeyboardAction(e -> navigateFileBy(1),
                KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, InputEvent.ALT_DOWN_MASK),
                JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
    }

    private void navigateFileBy(int delta) {
        if (myDisposed || myFilteredItems.isEmpty()) {
            return;
        }
        String selected = currentCombinedPath();
        if (selected == null) {
            selected = getSelectedPath();
        }
        int index = -1;
        for (int i = 0; i < myFilteredItems.size(); i++) {
            if (myFilteredItems.get(i).relPath.equals(selected)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            index = delta > 0 ? -1 : myFilteredItems.size();
        }
        int next = Math.max(0, Math.min(myFilteredItems.size() - 1, index + delta));
        ChangeItem item = myFilteredItems.get(next);
        mySuppressSelectionLoad = true;
        try {
            selectLeafByPath(item.relPath);
        } finally {
            mySuppressSelectionLoad = false;
        }
        scrollToFileInCombined(item.relPath);
    }

    private void recordNavigation(@NotNull String path) {
        if (myReplayingNav) {
            return;
        }
        if (myNavIndex >= 0 && myNavIndex < myNavHistory.size()
                && myNavHistory.get(myNavIndex).equals(path)) {
            return;
        }
        while (myNavHistory.size() > myNavIndex + 1) {
            myNavHistory.remove(myNavHistory.size() - 1);
        }
        myNavHistory.add(path);
        myNavIndex = myNavHistory.size() - 1;
    }

    private void navigateHistory(int delta) {
        if (myNavHistory.isEmpty()) {
            return;
        }
        int next = myNavIndex + delta;
        while (next >= 0 && next < myNavHistory.size() && !containsItem(myNavHistory.get(next))) {
            next += delta;
        }
        if (next < 0 || next >= myNavHistory.size()) {
            return;
        }
        String path = myNavHistory.get(next);
        LOG.info("Base Diff: history navigation " + (delta < 0 ? "back" : "forward") + " -> " + path);
        myNavIndex = next;
        myReplayingNav = true;
        try {
            myFilterAlarm.cancelAllRequests();
            if (!myFilterField.getText().isBlank()) {
                myFilterField.setText("");
            }
            applyFilter(path);
            scrollToFileInCombined(path);
        } finally {
            myReplayingNav = false;
        }
    }

    private boolean containsItem(@NotNull String path) {
        for (ChangeItem item : myAllItems) {
            if (item.relPath.equals(path)) {
                return true;
            }
        }
        return false;
    }

    private @Nullable Language resolveLanguage(@NotNull FileType fileType, @NotNull String fileName) {
        Language language = fileType instanceof LanguageFileType ? ((LanguageFileType) fileType).getLanguage() : null;
        if (language == null) {
            String lower = fileName.toLowerCase(Locale.ROOT);
            String id = lower.endsWith(".ets") ? "ExtendTypeScript"
                    : lower.endsWith(".hml") ? "Hml"
                    : lower.endsWith(".ts") ? "TypeScript"
                    : lower.endsWith(".js") ? "JavaScript" : null;
            if (id != null) {
                language = Language.findLanguageByID(id);
            }
        }
        if (language == null) {
            LOG.info("Base Diff: no language resolved for " + fileName + ", fileType=" + fileType.getName());
            return null;
        }
        try {
            if (SyntaxHighlighterFactory.getSyntaxHighlighter(language, myProject, null) == null) {
                LOG.info("Base Diff: no syntax highlighter for language " + language.getID() + ", using file type");
                return null;
            }
        } catch (Exception e) {
            LOG.info("Base Diff: syntax highlighter lookup failed for " + language.getID(), e);
            return null;
        }
        LOG.info("Base Diff: highlight " + fileName + " as " + language.getID() + " (fileType=" + fileType.getName() + ")");
        return language;
    }

    private @Nullable DiffRequest createHighlightedRequest(@NotNull Change change,
                                                          boolean includeWorkingTree,
                                                          @NotNull ProgressIndicator indicator) throws Exception {
        ContentRevision before = change.getBeforeRevision();
        ContentRevision after = change.getAfterRevision();
        FilePath path = after != null ? after.getFile() : before != null ? before.getFile() : null;
        if (path == null) {
            return null;
        }

        String beforeName = before != null ? before.getFile().getName() : path.getName();
        String afterName = after != null ? after.getFile().getName() : path.getName();
        FileType fileType = FileTypeManager.getInstance().getFileTypeByFileName(afterName);

        if (fileType.isBinary()) {
            ChangeDiffRequestProducer producer = ChangeDiffRequestProducer.create(myProject, change);
            return producer == null ? null : producer.process(new UserDataHolderBase(), indicator);
        }

        String beforeText = before == null ? null : before.getContent();
        String afterText = after == null ? null : after.getContent();
        if ((before != null && beforeText == null) || (after != null && afterText == null)) {
            ChangeDiffRequestProducer producer = ChangeDiffRequestProducer.create(myProject, change);
            return producer == null ? null : producer.process(new UserDataHolderBase(), indicator);
        }

        Language language = resolveLanguage(fileType, afterName);
        DiffContent left = before == null
                ? DiffContentFactory.getInstance().createEmpty()
                : DiffContentFactory.getInstance().create(myProject, beforeText, fileType);
        // In working-tree mode the right side must be writable so the platform offers the ">>" gutter
        // action to revert a single change. Use an in-memory editable document and write it back to the
        // file ourselves: binding a real file document here would enable daemon/PSI error highlighting
        // in the diff editor and paint unrelated red errors over the code.
        VirtualFile afterFile = after == null ? null : after.getFile().getVirtualFile();
        // Avoid building an editable document for a multi-megabyte file: document creation and the
        // gutter diff would dominate the UI thread.
        boolean huge = afterText != null && afterText.length() > 2_000_000;
        boolean editableRight = !huge && includeWorkingTree
                && afterFile != null && afterFile.isValid() && !afterFile.isDirectory();
        if (editableRight) {
            Document live = ApplicationManager.getApplication().runReadAction(
                    (com.intellij.openapi.util.Computable<Document>)
                            () -> FileDocumentManager.getInstance().getDocument(afterFile));
            if (live != null && FileDocumentManager.getInstance().isDocumentUnsaved(live)) {
                // Include unsaved edits that are not yet on disk. A saved document may be stale in the
                // VFS cache, so prefer the current-revision content in that case.
                afterText = live.getText();
            }
        }
        DiffContent right;
        if (after == null) {
            right = DiffContentFactory.getInstance().createEmpty();
        } else if (editableRight) {
            right = createEditableContent(afterText, fileType, afterFile);
        } else {
            right = DiffContentFactory.getInstance().create(myProject, afterText, fileType);
        }
        if (language != null) {
            // Makes DiffUtil.createEditorHighlighter take the language branch and build a lexer-only
            // (syntax) highlighter instead of a PSI highlighter that requires a real VirtualFile.
            left.putUserData(DiffUserDataKeys.LANGUAGE, language);
            right.putUserData(DiffUserDataKeys.LANGUAGE, language);
        }

        String title = ChangeDiffRequestProducer.getRequestTitle(change);
        String leftTitle = before == null ? "" : ChangeDiffRequestProducer.getRevisionTitleOrEmpty(before);
        String rightTitle = after == null ? "" : ChangeDiffRequestProducer.getRevisionTitleOrEmpty(after);
        if (includeWorkingTree) {
            rightTitle = "工作区（可编辑）";
        }
        SimpleDiffRequest request = new SimpleDiffRequest(title, left, right, leftTitle, rightTitle);
        if (includeWorkingTree) {
            // Makes the standard diff viewer treat this as "base vs local": the gutter action becomes
            // "revert this change" and applies the left hunk to the editable right document.
            request.putUserData(DiffUserDataKeysEx.LAST_REVISION_WITH_LOCAL, true);
            request.putUserData(DiffUserDataKeysEx.VCS_DIFF_RIGHT_CONTENT_TITLE, "工作区（可编辑）");
        }
        LOG.info("Base Diff: content type=" + fileType.getName() + ", language=" + language
                + ", file=" + afterName + ", editableRight=" + editableRight);
        return request;
    }

    private static @NotNull String describeRequest(@NotNull DiffRequest request) {
        if (!(request instanceof ContentDiffRequest)) {
            return request.getClass().getSimpleName();
        }
        StringBuilder result = new StringBuilder();
        for (DiffContent content : ((ContentDiffRequest) request).getContents()) {
            result.append(content.getClass().getSimpleName());
            if (content instanceof DocumentContent) {
                DocumentContent documentContent = (DocumentContent) content;
                result.append("[type=").append(documentContent.getContentType())
                        .append(", highlightFile=").append(documentContent.getHighlightFile()).append(']');
            }
            result.append(' ');
        }
        return result.toString();
    }

    private void clearDiff(@NotNull String message) {
        LOG.info("Base Diff: clearing diff view: " + message);
        disposeCombined();
        myPlaceholder.setText(toHtml(message));
        myDiffCards.show(myDiffHolder, CARD_PLACEHOLDER);
    }

    private void openStandardDiffWindow() {
        ChangeItem selected = getSelectedItem();
        if (selected == null) {
            return;
        }
        openDiffChainWindow(selected.change);
    }

    /**
     * "Show All Files In One Diff View": ask the platform combined viewer to lay every file out in a
     * single scrollable window instead of one diff at a time. Producers stay lazy, so only the
     * blocks the viewer preloads are actually read from Git.
     */
    /** Scroll the single continuous view to the given file without rebuilding it. */
    private void scrollToFileInCombined(@NotNull String relativePath) {
        ensureCombinedView();
        if (myCombinedProcessor == null) {
            return;
        }
        Object viewer = combinedViewer(myCombinedProcessor);
        if (viewer == null) {
            return;
        }
        Object blockId = null;
        for (CombinedBlockProducer block : myCombinedProcessor.getBlocks()) {
            if (block.getId() instanceof CombinedPathBlockId pathId
                    && relativePath.equals(String.valueOf(pathId.getTag()))) {
                blockId = block.getId();
                break;
            }
        }
        if (blockId == null) {
            LOG.info("Base Diff: navigate failed, block not found: " + relativePath);
            return;
        }
        try {
            Class<?> policyClass = Class.forName("com.intellij.diff.tools.combined.CombinedDiffViewer$ScrollPolicy");
            Object policy = policyClass.getField("SCROLL_TO_BLOCK").get(null);
            java.lang.reflect.Method select = viewer.getClass().getMethod("selectDiffBlock",
                    Class.forName("com.intellij.diff.tools.combined.CombinedBlockId"), boolean.class, policyClass);
            select.invoke(viewer, blockId, false, policy);
            // Navigation wins over a rebuild's pending scroll restore.
            myCombinedScrollAlarm.cancelAllRequests();
            myRestoringCombinedScroll = false;
            myCombinedScrollTarget = -1;
            myScrollGuardUntil = 0;
            myCombinedAnchorPath = relativePath;
            recordNavigation(relativePath);
            schedulePersistPosition();
            LOG.info("Base Diff: navigated to " + relativePath);
        } catch (ReflectiveOperationException e) {
            LOG.warn("Base Diff: failed to scroll combined view to " + relativePath, e);
        }
    }

    // ---------------------------------------------------------------- inline Git blame

    /** Content revision behind one side of a block, used to compute its blame. */
    private static final class BlameSource {
        final FilePath path;
        final VcsRevisionNumber revision;
        final VirtualFile file;
        final boolean working;

        BlameSource(@Nullable FilePath path, @Nullable VcsRevisionNumber revision,
                    @Nullable VirtualFile file, boolean working) {
            this.path = path;
            this.revision = revision;
            this.file = file;
            this.working = working;
        }
    }

    private static final class BlameAttachment {
        final String key;
        final boolean working;
        final List<TextAnnotationGutterProvider> providers;

        BlameAttachment(@NotNull String key, boolean working,
                        @NotNull List<TextAnnotationGutterProvider> providers) {
            this.key = key;
            this.working = working;
            this.providers = providers;
        }
    }

    /**
     * Show the same per-line date/author columns as the IDE's built-in Git annotations: the platform
     * exposes blame through FileAnnotation aspects, which we install into the two diff editors'
     * gutters. Only side-by-side blocks (two editors) are annotated to avoid guessing the order of
     * unified diff lines.
     */
    private void scanBlameEditors() {
        if (myDisposed || myCombinedProcessor == null) {
            return;
        }
        Object viewer = combinedViewer(myCombinedProcessor);
        if (!(viewer instanceof CombinedDiffViewer combinedViewer)) {
            return;
        }
        Map<?, ?> blocks = diffBlocks(combinedViewer);
        if (blocks == null) {
            return;
        }
        myBlameProviders.keySet().removeIf(Editor::isDisposed);
        myBlamePopupHandlers.keySet().removeIf(Editor::isDisposed);
        for (Map.Entry<?, ?> entry : blocks.entrySet()) {
            if (!(entry.getKey() instanceof CombinedPathBlockId pathId)) {
                continue;
            }
            String path = tagOf(pathId);
            if (path == null || !(entry.getValue() instanceof CombinedDiffBlock<?> block)) {
                continue;
            }
            trackBlockCollapse(block, path);
            List<Editor> editors = new ArrayList<>();
            collectBlameEditors(block.getBody(), editors);
            if (editors.isEmpty()) {
                continue;
            }
            editors.sort(java.util.Comparator.comparingInt(e -> e.getContentComponent().getX()));
            for (int i = 0; i < editors.size(); i++) {
                trackInnerScroll(editors.get(i), innerKey(path, i, editors.size()));
            }
            restorePendingInnerScrolls(path, editors);
            for (Editor editor : editors) {
                installBlamePopupAction(editor);
            }
            if (!myBlameEnabled || editors.size() < 2
                    || !editors.get(0).getContentComponent().isShowing()) {
                continue;
            }
            attachBlame(editors.get(0), myBlameBase.get(path), "base");
            attachBlame(editors.get(1), myBlameTarget.get(path), "target");
        }
    }

    /**
     * Add the blame toggle directly to the action group the diff viewer already installed for its
     * right-click menu (collapse/whitespace/highlighting). Mutating that group is more reliable
     * than replacing the popup handler, which other installed handlers can still shadow.
     */
    private void installBlamePopupAction(@NotNull Editor editor) {
        if (!(editor instanceof EditorImpl impl) || myBlamePopupHandlers.containsKey(editor)) {
            return;
        }
        for (EditorPopupHandler handler : new ArrayList<>(impl.getPopupHandlers())) {
            if (!(handler instanceof ContextMenuPopupHandler menu)) {
                continue;
            }
            if (handler instanceof ContextMenuPopupHandler.ById byId) {
                // This variant resolves a registered action group by id at popup time; wrap it so the
                // menu keeps all original entries plus our toggle.
                impl.uninstallPopupHandler(handler);
                ContextMenuPopupHandler replacement = new ContextMenuPopupHandler() {
                    @Override
                    public @Nullable ActionGroup getActionGroup(@NotNull EditorMouseEvent event) {
                        DefaultActionGroup combined = new DefaultActionGroup();
                        ActionGroup original = byId.getActionGroup(event);
                        if (original != null) {
                            combined.add(original);
                        }
                        combined.addSeparator();
                        combined.add(new ToggleBlamePopupAction());
                        return combined;
                    }
                };
                impl.installPopupHandler(replacement);
                myBlamePopupHandlers.put(editor, replacement);
                LOG.info("Base Diff: blame toggle added to diff context menu (ById wrapper)");
                return;
            }
            try {
                java.lang.reflect.Field field = popupGroupField(handler.getClass());
                field.setAccessible(true);
                Object value = field.get(handler);
                if (value instanceof DefaultActionGroup group) {
                    boolean installed = false;
                    for (var action : group.getChildren((AnActionEvent) null)) {
                        if (action instanceof ToggleBlamePopupAction) {
                            installed = true;
                            break;
                        }
                    }
                    if (!installed) {
                        group.addSeparator();
                        group.add(new ToggleBlamePopupAction());
                    }
                    myBlamePopupHandlers.put(editor, menu);
                    LOG.info("Base Diff: blame toggle added to diff context menu ("
                            + handler.getClass().getSimpleName() + ")");
                    return;
                }
            } catch (ReflectiveOperationException e) {
                String className = handler.getClass().getName();
                if (myBlamePopupFailureClasses.add(className)) {
                    LOG.info("Base Diff: cannot access diff popup group in " + className + ": " + e);
                }
            }
        }
    }

    private static @NotNull java.lang.reflect.Field popupGroupField(@NotNull Class<?> type)
            throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                return current.getDeclaredField("myActionGroup");
            } catch (NoSuchFieldException ignored) {
                // Field may be declared in a superclass (anonymous Simple subclasses).
            }
        }
        throw new NoSuchFieldException("myActionGroup");
    }

    private final class ToggleBlamePopupAction extends DumbAwareAction {
        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            setBlameEnabled(!myBlameEnabled);
        }

        @Override
        public void update(@NotNull AnActionEvent event) {
            event.getPresentation().setText(myBlameEnabled
                    ? "Hide Git Blame" : "Annotate with Git Blame");
            event.getPresentation().setEnabled(myCombinedProcessor != null);
        }
    }

    private static @NotNull String innerKey(@NotNull String path, int index, int count) {
        return path + (count > 1 && index == count - 1 ? "|R" : "|L");
    }

    private void trackInnerScroll(@NotNull Editor editor, @NotNull String key) {
        if (myInnerEditorKeys.containsKey(editor)) {
            return;
        }
        myInnerEditorKeys.put(editor, key);
        if (myInnerAnchors.containsKey(key)) {
            myInnerPendingKeys.add(key);
            myInnerRestoreAttempts.putIfAbsent(key, 0);
        }
        editor.getScrollingModel().addVisibleAreaListener(event -> {
            if (myDisposed || !myInnerEditorKeys.containsKey(editor)) {
                return;
            }
            if (myInnerPendingKeys.contains(key)
                    || System.currentTimeMillis() < myInnerSuppressUntil.getOrDefault(key, 0L)) {
                return;
            }
            java.awt.Rectangle area = editor.getScrollingModel().getVisibleArea();
            int visualLine = editor.yToVisualLine(area.y);
            int logicalLine = editor.visualToLogicalPosition(new VisualPosition(visualLine, 0)).line;
            int deltaY = area.y - editor.visualLineToY(visualLine);
            myInnerAnchors.put(key, new InnerAnchor(logicalLine, deltaY));
        });
    }

    private void restorePendingInnerScrolls(@NotNull String path, @NotNull List<Editor> editors) {
        for (int i = 0; i < editors.size(); i++) {
            Editor editor = editors.get(i);
            String key = innerKey(path, i, editors.size());
            if (!myInnerPendingKeys.contains(key)) {
                continue;
            }
            InnerAnchor anchor = myInnerAnchors.get(key);
            if (anchor == null) {
                myInnerPendingKeys.remove(key);
                continue;
            }
            if (editor.isDisposed()) {
                myInnerPendingKeys.remove(key);
                myInnerRestoreAttempts.remove(key);
                continue;
            }
            int visualLine = editor.logicalToVisualPosition(new LogicalPosition(anchor.line, 0)).line;
            int target = Math.max(0, editor.visualLineToY(visualLine) + anchor.deltaY);
            int current = editor.getScrollingModel().getVerticalScrollOffset();
            if (Math.abs(current - target) > 2) {
                editor.getScrollingModel().scrollVertically(target);
            }
            int attempts = myInnerRestoreAttempts.getOrDefault(key, 0) + 1;
            if (attempts >= 4 || Math.abs(editor.getScrollingModel().getVerticalScrollOffset() - target) <= 2) {
                myInnerPendingKeys.remove(key);
                myInnerRestoreAttempts.remove(key);
                myInnerSuppressUntil.put(key, System.currentTimeMillis() + 800);
                LOG.info("Base Diff: inner scroll restored to line " + anchor.line + " in " + path);
            } else {
                myInnerRestoreAttempts.put(key, attempts);
            }
        }
    }

    private void trackBlockCollapse(@NotNull CombinedDiffBlock<?> block, @NotNull String path) {
        if (!(block instanceof CombinedCollapsibleDiffBlock<?> collapsible)) {
            return;
        }
        if (!myCollapseSeenBlocks.add(block)) {
            return;
        }
        collapsible.addListener(new CombinedDiffBlockListener() {
            @Override
            public void onCollapseStateChanged(com.intellij.diff.tools.combined.CombinedBlockId blockId,
                                               boolean collapsed) {
                if (myDisposed) {
                    return;
                }
                if (collapsed) {
                    myCollapsedPaths.add(path);
                } else {
                    myCollapsedPaths.remove(path);
                }
                LOG.info("Base Diff: block " + (collapsed ? "collapsed: " : "expanded: ") + path);
                schedulePersistCollapsed();
            }
        }, this);
        if (myCollapsedPaths.contains(path)) {
            collapsible.setCollapsed(true);
            LOG.info("Base Diff: restored collapsed block " + path);
        }
    }

    private void schedulePersistCollapsed() {
        if (myDisposed) {
            return;
        }
        myCollapseAlarm.cancelAllRequests();
        myCollapseAlarm.addRequest(() -> {
            if (myDisposed || mySnapshot == null || mySnapshot.repoPath == null) {
                return;
            }
            myService.setCollapsedFiles(mySnapshot.repoPath, myCollapsedPaths);
            LOG.info("Base Diff: saved collapsed blocks=" + myCollapsedPaths.size());
        }, 300);
    }

    private static @Nullable Map<?, ?> diffBlocks(@NotNull CombinedDiffViewer viewer) {
        try {
            java.lang.reflect.Field field = viewer.getClass().getDeclaredField("diffBlocks");
            field.setAccessible(true);
            return field.get(viewer) instanceof Map<?, ?> map ? map : null;
        } catch (ReflectiveOperationException e) {
            LOG.warn("Base Diff: combined diff blocks unavailable", e);
            return null;
        }
    }

    private static void collectBlameEditors(@Nullable Component component, @NotNull List<Editor> out) {
        if (component instanceof EditorComponentImpl editorComponent) {
            Editor editor = editorComponent.getEditor();
            if (!editor.isDisposed()) {
                out.add(editor);
            }
            return;
        }
        if (component instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                collectBlameEditors(child, out);
            }
        }
    }

    private void attachBlame(@NotNull Editor editor, @Nullable BlameSource source, @NotNull String side) {
        if (source == null || source.path == null || myBlameProviders.containsKey(editor)) {
            return;
        }
        String key = blameKey(side, source);
        if (myBlameFailed.contains(key)) {
            return;
        }
        FileAnnotation annotation = myBlameAnnotations.get(key);
        if (annotation == null) {
            loadBlame(source, key);
            return;
        }
        LineAnnotationAspect date = null;
        LineAnnotationAspect author = null;
        for (LineAnnotationAspect aspect : annotation.getAspects()) {
            if (LineAnnotationAspect.DATE.equals(aspect.getId())) {
                date = aspect;
            } else if (LineAnnotationAspect.AUTHOR.equals(aspect.getId())) {
                author = aspect;
            }
        }
        if (date == null && author == null) {
            return;
        }
        List<TextAnnotationGutterProvider> providers = new ArrayList<>();
        if (date != null) {
            providers.add(new AspectBlameProvider(annotation, date));
        }
        if (author != null) {
            providers.add(new AspectBlameProvider(annotation, author));
        }
        EditorGutter gutter = editor.getGutter();
        for (TextAnnotationGutterProvider provider : providers) {
            gutter.registerTextAnnotation(provider);
        }
        myBlameProviders.put(editor, new BlameAttachment(key, source.working, providers));
        LOG.info("Base Diff: blame attached, columns=" + providers.size() + ", key=" + key);
    }

    private static @NotNull String blameKey(@NotNull String side, @NotNull BlameSource source) {
        String revision = source.working ? "work" : source.revision == null ? "?" : source.revision.asString();
        return side + '|' + source.path + '|' + revision;
    }

    private void loadBlame(@NotNull BlameSource source, @NotNull String key) {
        if (!myBlameLoading.add(key)) {
            return;
        }
        String path = source.path == null ? "" : source.path.getPath();
        LOG.info("Base Diff: blame loading, key=" + key);
        new Task.Backgroundable(myProject, "Git Blame: " + path, false) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                FileAnnotation annotation = null;
                try {
                    annotation = annotateBlame(source);
                } catch (VcsException | RuntimeException e) {
                    LOG.warn("Base Diff: git blame failed for " + path, e);
                }
                if (annotation != null) {
                    LOG.info("Base Diff: blame loaded, key=" + key
                            + ", lines=" + annotation.getLineCount()
                            + ", aspects=" + annotation.getAspects().length);
                }
                FileAnnotation result = annotation;
                ApplicationManager.getApplication().invokeLater(() -> {
                    myBlameLoading.remove(key);
                    if (myDisposed) {
                        if (result != null) {
                            result.close();
                        }
                        return;
                    }
                    if (result == null) {
                        myBlameFailed.add(key);
                    } else {
                        FileAnnotation old = myBlameAnnotations.put(key, result);
                        if (old != null) {
                            old.close();
                        }
                    }
                    scanBlameEditors();
                }, ModalityState.any());
            }
        }.queue();
    }

    private @Nullable FileAnnotation annotateBlame(@NotNull BlameSource source) throws VcsException {
        GitAnnotationProvider provider = new GitAnnotationProvider(myProject);
        if (source.working && source.file != null) {
            return provider.annotate(source.file);
        }
        if (source.revision != null && source.path != null) {
            return provider.annotate(source.path, source.revision);
        }
        if (source.file != null) {
            return provider.annotate(source.file);
        }
        return null;
    }

    private void rebuildBlameSources(@NotNull BaseDiffService.Snapshot snapshot) {
        myBlameBase.clear();
        myBlameTarget.clear();
        if (snapshot.status != BaseDiffService.Status.READY) {
            return;
        }
        for (Change change : snapshot.changes) {
            String path = BaseDiffService.getChangePath(change, snapshot.repoPath);
            BlameSource before = blameSource(change.getBeforeRevision());
            BlameSource after = blameSource(change.getAfterRevision());
            if (before != null) {
                myBlameBase.put(path, before);
            }
            if (after != null) {
                myBlameTarget.put(path, after);
            }
        }
    }

    private static @Nullable BlameSource blameSource(@Nullable ContentRevision revision) {
        if (revision == null) {
            return null;
        }
        FilePath path = revision.getFile();
        VirtualFile file = path == null ? null : path.getVirtualFile();
        boolean working = revision.getClass().getSimpleName().contains("CurrentContentRevision");
        VcsRevisionNumber number = null;
        if (!working) {
            try {
                number = revision.getRevisionNumber();
            } catch (RuntimeException ignored) {
                // Some revisions cannot provide a number; fall back to the VirtualFile below.
            }
        }
        if (path == null && file == null) {
            return null;
        }
        return new BlameSource(path, number, file, working);
    }

    /** Recompute the target-side blame after file content changed. */
    private void invalidateWorkingBlame() {
        LOG.info("Base Diff: invalidating working-tree blame (providers=" + myBlameProviders.size() + ")");
        for (Map.Entry<Editor, BlameAttachment> entry : new ArrayList<>(myBlameProviders.entrySet())) {
            BlameAttachment attachment = entry.getValue();
            if (!attachment.working) {
                continue;
            }
            Editor editor = entry.getKey();
            if (!editor.isDisposed()) {
                try {
                    editor.getGutter().closeTextAnnotations(attachment.providers);
                } catch (RuntimeException ignored) {
                }
            }
            myBlameProviders.remove(editor);
        }
        myBlameAnnotations.keySet().removeIf(key -> key.contains("|work|"));
        myBlameLoading.removeIf(key -> key.contains("|work|"));
        myBlameFailed.removeIf(key -> key.contains("|work|"));
    }

    private void closeBlameProviders() {
        for (Map.Entry<Editor, BlameAttachment> entry : new ArrayList<>(myBlameProviders.entrySet())) {
            Editor editor = entry.getKey();
            if (editor.isDisposed()) {
                continue;
            }
            try {
                editor.getGutter().closeTextAnnotations(entry.getValue().providers);
            } catch (RuntimeException ignored) {
            }
        }
        int closed = myBlameProviders.size();
        myBlameProviders.clear();
        if (closed > 0) {
            LOG.info("Base Diff: closed " + closed + " blame column set(s)");
        }
    }

    private void setBlameEnabled(boolean enabled) {
        LOG.info("Base Diff: blame display " + (enabled ? "enabled" : "disabled"));
        myBlameEnabled = enabled;
        myService.setShowBlame(enabled);
        if (enabled) {
            myBlameFailed.clear();
            scanBlameEditors();
        } else {
            closeBlameProviders();
        }
    }

    private static final class AspectBlameProvider implements TextAnnotationGutterProvider {
        private final FileAnnotation annotation;
        private final LineAnnotationAspect aspect;

        AspectBlameProvider(@NotNull FileAnnotation annotation, @NotNull LineAnnotationAspect aspect) {
            this.annotation = annotation;
            this.aspect = aspect;
        }

        @Override
        public @Nullable String getLineText(int line, @Nullable Editor editor) {
            if (line < 0 || line >= annotation.getLineCount()) {
                return "";
            }
            try {
                String value = aspect.getValue(line);
                if (value != null && LineAnnotationAspect.AUTHOR.equals(aspect.getId())) {
                    return authorName(value);
                }
                return value;
            } catch (RuntimeException e) {
                return "";
            }
        }

        /** The platform author aspect is "name &lt;email&gt;"; the gutter only needs the name. */
        private static @NotNull String authorName(@NotNull String value) {
            int emailStart = value.indexOf('<');
            String name = emailStart > 0 ? value.substring(0, emailStart).trim() : value.trim();
            return name.isEmpty() ? value : name;
        }

        @Override
        public @Nullable String getToolTip(int line, @Nullable Editor editor) {
            if (line < 0 || line >= annotation.getLineCount()) {
                return null;
            }
            try {
                String tooltip = aspect.getTooltipText(line);
                if (tooltip != null && LineAnnotationAspect.AUTHOR.equals(aspect.getId())) {
                    return authorName(tooltip);
                }
                return tooltip;
            } catch (RuntimeException e) {
                return null;
            }
        }

        @Override
        public com.intellij.openapi.editor.colors.EditorFontType getStyle(int line, @Nullable Editor editor) {
            try {
                return aspect.getStyle(line);
            } catch (RuntimeException e) {
                return com.intellij.openapi.editor.colors.EditorFontType.PLAIN;
            }
        }

        @Override
        public com.intellij.openapi.editor.colors.ColorKey getColor(int line, @Nullable Editor editor) {
            try {
                return aspect.getColor(line);
            } catch (RuntimeException e) {
                return null;
            }
        }

        @Override
        public java.awt.Color getBgColor(int line, @Nullable Editor editor) {
            try {
                return aspect.getBgColor(line);
            } catch (RuntimeException e) {
                return null;
            }
        }

        @Override
        public @NotNull List<com.intellij.openapi.actionSystem.AnAction> getPopupActions(int line,
                                                                                       @Nullable Editor editor) {
            return List.of();
        }

        @Override
        public void gutterClosed() {
            // The annotation itself is closed when the combined viewer is disposed.
        }
    }

    private static @Nullable Object combinedViewer(@NotNull CombinedDiffComponentProcessor processor) {
        try {
            java.lang.reflect.Field field = processor.getClass().getDeclaredField("combinedViewer");
            field.setAccessible(true);
            return field.get(processor);
        } catch (ReflectiveOperationException e) {
            LOG.warn("Base Diff: combined viewer field unavailable", e);
            return null;
        }
    }

    /**
     * The file at the top of the continuous view. Reads the real viewport geometry: the platform's
     * getCurrentBlockId() only tracks the selected block and stays stale after a plain scroll or a
     * failed position restore, which made "定位" jump to the wrong file.
     */
    private @Nullable String currentCombinedPath() {
        if (myCombinedProcessor == null) {
            return null;
        }
        Object viewer = combinedViewer(myCombinedProcessor);
        if (viewer instanceof CombinedDiffViewer combinedViewer) {
            String visible = visibleCombinedPath(combinedViewer);
            if (visible != null) {
                return visible;
            }
            CombinedBlockId blockId = combinedViewer.getCurrentBlockId();
            if (blockId instanceof CombinedPathBlockId pathId) {
                return tagOf(pathId);
            }
        }
        return null;
    }

    private static @Nullable String visibleCombinedPath(@NotNull CombinedDiffViewer viewer) {
        try {
            java.lang.reflect.Field field = viewer.getClass().getDeclaredField("blocksPanel");
            field.setAccessible(true);
            if (!(field.get(viewer) instanceof CombinedDiffBlocksPanel blocksPanel)) {
                return null;
            }
            List<BlockBounds> allBounds = blocksPanel.getBlockBounds();
            if (allBounds.isEmpty()) {
                return null;
            }
            int top = blocksPanel.getVisibleRect().y;
            JScrollPane pane = findScrollPane(viewer.getComponent());
            javax.swing.JScrollBar bar = pane == null ? null : pane.getVerticalScrollBar();
            int value = bar == null ? 0 : bar.getValue();
            // getVisibleRect() can stay 0 right after setBlocks, before the new panel is laid out.
            // A zero top with a scrolled scrollbar otherwise resolves to the first file and made the
            // fallback location jump to the top.
            boolean unreliable = bar != null && value > 0
                    && (top <= 0 || top < allBounds.get(0).getMaxY());
            if (unreliable) {
                int maxScroll = bar.getMaximum() - bar.getVisibleAmount();
                int contentBottom = allBounds.get(allBounds.size() - 1).getMaxY();
                if (maxScroll > 0 && contentBottom > 0) {
                    top = (int) ((long) value * contentBottom / maxScroll);
                    LOG.info("Base Diff: visible rect stale, using proportional top=" + top
                            + " (value=" + value + ", max=" + maxScroll + ")");
                }
            }
            BlockBounds best = null;
            BlockBounds last = null;
            for (BlockBounds bounds : allBounds) {
                last = bounds;
                if (bounds.getMinY() <= top && top < bounds.getMaxY()) {
                    best = bounds;
                    break;
                }
                if (bounds.getMinY() > top) {
                    best = bounds;
                    break;
                }
            }
            if (best == null) {
                best = last;
            }
            if (best == null) {
                return null;
            }
            return best.getBlockId() instanceof CombinedPathBlockId pathId ? tagOf(pathId) : null;
        } catch (ReflectiveOperationException e) {
            LOG.warn("Base Diff: blocks panel unavailable", e);
            return null;
        }
    }

    private static @Nullable String tagOf(@NotNull CombinedPathBlockId pathId) {
        Object tag = pathId.getTag();
        return tag == null ? null : String.valueOf(tag);
    }

    /**
     * "定位": expand and select the file that is currently shown in the continuous diff so the user
     * can see where it sits in the whole change tree.
     */
    private void locateCurrentFileInTree() {
        if (myDisposed) {
            return;
        }
        String path = currentCombinedPath();
        if (path == null) {
            path = getSelectedPath();
        }
        if (path == null) {
            return;
        }
        String query = myFilterField.getText().trim();
        if (!query.isEmpty()
                && !path.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) {
            // The target is filtered out; clear the filter so the tree can show it.
            myFilterField.setText("");
        }
        mySuppressSelectionLoad = true;
        try {
            selectLeafByPath(path);
        } finally {
            mySuppressSelectionLoad = false;
        }
        TreePath selection = myTree.getSelectionPath();
        if (selection != null) {
            myTree.scrollPathToVisible(selection);
        }
    }

    private void reloadCombinedFromFirst() {
        LOG.info("Base Diff: reload requested, restarting from first file");
        disposeCombined();
        // disposeCombined records the current file for recovery; an explicit reload must forget it.
        myCombinedAnchorPath = null;
        myCombinedScrollTarget = -1;
        if (mySnapshot != null && mySnapshot.repoPath != null) {
            myService.setLastFile(mySnapshot.repoPath, null);
        }
        ensureCombinedView();
    }

    /** Persist the reading position so a later IDE session can restore it. */
    private void schedulePersistPosition() {
        if (myDisposed) {
            return;
        }
        myPositionAlarm.cancelAllRequests();
        myPositionAlarm.addRequest(this::persistPositionNow, 300);
    }

    private void persistPositionNow() {
        if (mySnapshot == null || mySnapshot.repoPath == null) {
            return;
        }
        String path = myCombinedAnchorPath;
        if (path != null) {
            myService.setLastFile(mySnapshot.repoPath, path);
            LOG.info("Base Diff: saved reading position " + path);
        }
    }

    /**
     * The tool window now has a single continuous view. Create it once and reuse it; ordinary file
     * changes refresh block contents without destroying the viewer.
     */
    private void ensureCombinedView() {
        if (myDisposed || mySnapshot == null || mySnapshot.status != BaseDiffService.Status.READY
                || mySnapshot.changes.isEmpty() || myCombinedProcessor != null) {
            return;
        }
        if (!myCollapsedStateLoaded) {
            myCollapsedStateLoaded = true;
            myCollapsedPaths.addAll(myService.getCollapsedFiles(mySnapshot.repoPath));
            LOG.info("Base Diff: loaded collapsed blocks=" + myCollapsedPaths.size());
        }
        if (myCombinedAnchorPath == null && myCombinedScrollTarget < 0) {
            // A new IDE session: resume the file that was being read last time.
            String saved = myService.getLastFile(mySnapshot.repoPath);
            if (saved != null && containsItem(saved)) {
                myCombinedAnchorPath = saved;
                LOG.info("Base Diff: resuming saved reading position " + saved);
            } else {
                LOG.info("Base Diff: no saved reading position (saved=" + saved + ")");
            }
        }
        List<CombinedBlockProducer> blocks = createCombinedBlocks();
        if (blocks.isEmpty()) {
            return;
        }
        LOG.info("Base Diff: creating continuous view, blocks=" + blocks.size()
                + ", scrollTarget=" + myCombinedScrollTarget + ", anchor=" + myCombinedAnchorPath);
        CombinedDiffManagerImpl manager = new CombinedDiffManagerImpl(myProject);
        CombinedDiffComponentProcessor processor = createCombinedProcessor(manager);
        if (processor == null) {
            return;
        }
        processor.setBlocks(blocks);
        myCombinedSignature = combinedSignature(mySnapshot);
        myCombinedProcessor = processor;
        myDiffHolder.add(processor.getComponent(), CARD_COMBINED);
        myDiffCards.show(myDiffHolder, CARD_COMBINED);
        installCombinedScrollTracking(processor);
        myBlameTimer.restart();
        scanBlameEditors();
        int target = myCombinedScrollTarget;
        if (target > 0) {
            JScrollPane pane = combinedScrollPane();
            if (pane != null) {
                myRestoringCombinedScroll = true;
                myScrollStableAttempts = 0;
                myScrollGuardUntil = System.currentTimeMillis() + 5000;
                restoreCombinedScroll(pane, target, 0);
            }
        } else if (myCombinedAnchorPath != null && containsItem(myCombinedAnchorPath)) {
            // The viewer was recreated (e.g. it had briefly gone empty). Put the user back at the
            // file they were reading instead of silently restarting from the first one.
            String anchor = myCombinedAnchorPath;
            SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(
                    () -> scrollToFileInCombined(anchor)));
        }
    }

    /**
     * Remember the offset and the visible file whenever the user scrolls, so every later rebuild
     * can return there. Programmatic restores are ignored.
     */
    private void installCombinedScrollTracking(@NotNull CombinedDiffComponentProcessor processor) {
        JScrollPane pane = combinedScrollPane();
        if (pane == null || pane.getVerticalScrollBar() == null) {
            LOG.warn("Base Diff: combined scroll tracking unavailable (pane=" + pane + ")");
            return;
        }
        myCombinedPane = pane;
        // A new user gesture takes precedence over any delayed layout restoration.
        pane.addMouseWheelListener(event -> cancelCombinedScrollRestore());
        pane.getVerticalScrollBar().addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                cancelCombinedScrollRestore();
            }
        });
        pane.getVerticalScrollBar().addAdjustmentListener(event -> {
            if (myDisposed || myRestoringCombinedScroll || myCombinedProcessor != processor) {
                return;
            }
            int value = pane.getVerticalScrollBar().getValue();
            if (value == 0 && myCombinedScrollTarget > 0
                    && System.currentTimeMillis() < myScrollGuardUntil) {
                int target = myCombinedScrollTarget;
                LOG.info("Base Diff: restored offset was reset to 0 programmatically, re-applying "
                        + target);
                // Re-apply once on the next event-loop turn; the final clamp after asynchronous
                // block layout is what produced this event.
                myRestoringCombinedScroll = true;
                SwingUtilities.invokeLater(() -> {
                    if (myDisposed) {
                        myRestoringCombinedScroll = false;
                        return;
                    }
                    javax.swing.JScrollBar bar = pane.getVerticalScrollBar();
                    if (bar != null && bar.getValue() == 0) {
                        bar.setValue(Math.min(target, bar.getMaximum()));
                    }
                    myRestoringCombinedScroll = false;
                });
                return;
            }
            myCombinedScrollTarget = value;
            String path = currentCombinedPath();
            if (value == 0) {
                LOG.info("Base Diff: user scrolled to top, clearing saved offset");
            }
            if (path != null) {
                myCombinedAnchorPath = path;
                schedulePersistPosition();
            }
        });
    }

    private void cancelCombinedScrollRestore() {
        myCombinedScrollAlarm.cancelAllRequests();
        myRestoringCombinedScroll = false;
        myScrollGuardUntil = 0;
    }

    private @NotNull List<CombinedBlockProducer> createCombinedBlocks() {
        List<CombinedBlockProducer> blocks = new ArrayList<>();
        if (mySnapshot == null || mySnapshot.status != BaseDiffService.Status.READY) {
            return blocks;
        }
        boolean includeWorkingTree = mySnapshot.includeWorkingTree;
        for (Change change : mySnapshot.changes) {
            String relPath = BaseDiffService.getChangePath(change, mySnapshot.repoPath);
            ContentRevision revision = change.getAfterRevision() != null
                    ? change.getAfterRevision()
                    : change.getBeforeRevision();
            if (revision == null) {
                continue;
            }
            DiffRequestProducer producer = createProducer(change, relPath, includeWorkingTree);
            blocks.add(new CombinedBlockProducer(
                    new CombinedPathBlockId(revision.getFile(), change.getFileStatus(), relPath), producer));
        }
        return blocks;
    }

    private @NotNull String combinedSignature(@NotNull BaseDiffService.Snapshot snapshot) {
        StringBuilder builder = new StringBuilder();
        builder.append(snapshot.repoPath).append('|').append(snapshot.baseHash).append('|')
                .append(snapshot.includeWorkingTree).append('|');
        for (Change change : snapshot.changes) {
            builder.append(BaseDiffService.getChangePath(change, snapshot.repoPath)).append(':')
                    .append(change.getFileStatus() == null ? "" : change.getFileStatus().getId()).append(';');
        }
        return builder.toString();
    }

    /**
     * The combined viewer keeps lazy DiffRequest snapshots, so it must be handed fresh producers when
     * a file or the working tree changes. Preserve the vertical scroll position across the rebuild.
     */
    private void refreshCombinedView() {
        if (myDisposed || myCombinedProcessor == null) {
            return;
        }
        List<CombinedBlockProducer> blocks = createCombinedBlocks();
        if (blocks.isEmpty()) {
            LOG.info("Base Diff: refresh skipped, no blocks");
            return;
        }
        JScrollPane scrollPane = combinedScrollPane();
        int live = scrollPane == null || scrollPane.getVerticalScrollBar() == null
                ? -1 : scrollPane.getVerticalScrollBar().getValue();
        if (scrollPane == null) {
            LOG.warn("Base Diff: combined scroll pane unavailable, live scroll unknown");
        }
        // The platform can zero the scrollbar on its own during block content updates without any
        // user scroll. A genuine scroll to the top is recorded by the adjustment listener (the
        // target becomes 0), so in that case keep the last known offset and file anchor.
        boolean programmaticZero = live == 0 && myCombinedScrollTarget > 0;
        String anchor = currentCombinedPath();
        if (anchor != null && !programmaticZero) {
            myCombinedAnchorPath = anchor;
        } else if (programmaticZero && myCombinedAnchorPath != null) {
            anchor = myCombinedAnchorPath;
        }
        invalidateWorkingBlame();
        // Content edits (save / AI edit) do not change the block layout. Rebuilding every block in
        // that case is what used to reset the scrollbar; reload the loaded requests in place.
        List<CombinedBlockProducer> currentBlocks = myCombinedProcessor.getBlocks();
        String oldLayout = blockLayoutKey(currentBlocks);
        String newLayout = blockLayoutKey(blocks);
        if (oldLayout.equals(newLayout)) {
            try {
                if (live > 0 && scrollPane != null) {
                    myCombinedScrollTarget = live;
                    myRestoringCombinedScroll = true;
                }
                reloadCombinedInPlace(blocks);
                if (myRestoringCombinedScroll && scrollPane != null) {
                    myScrollStableAttempts = 0;
                    myScrollGuardUntil = System.currentTimeMillis() + 5000;
                    restoreCombinedScroll(scrollPane, myCombinedScrollTarget, 0);
                }
                LOG.info("Base Diff: content reloaded in place, blocks=" + blocks.size()
                        + ", live=" + live + ", scrollTarget=" + myCombinedScrollTarget
                        + ", restoring=" + myRestoringCombinedScroll + ", anchor=" + anchor);
                return;
            } catch (ReflectiveOperationException e) {
                myRestoringCombinedScroll = false;
                LOG.warn("Base Diff: in-place reload unavailable, falling back to setBlocks", e);
            }
        }
        int scroll = -1;
        if (live >= 0) {
            if (myRestoringCombinedScroll && myCombinedScrollTarget >= 0) {
                // A restore is already pending; setBlocks may have reset the live bar to 0.
                scroll = myCombinedScrollTarget;
            } else if (programmaticZero) {
                scroll = myCombinedScrollTarget;
                LOG.info("Base Diff: live scroll is 0 without a user scroll, keeping last offset "
                        + scroll);
            } else {
                // No restore in flight: the live bar reflects the real position. The stored target
                // can be stale after the platform clamps the scrollbar during layout.
                scroll = live;
                myCombinedScrollTarget = live;
            }
        }
        LOG.info("Base Diff: refreshing continuous view, blocks=" + blocks.size()
                + ", scrollTarget=" + scroll + ", anchor=" + anchor);
        if (scroll > 0 && scrollPane != null) {
            myRestoringCombinedScroll = true;
        }
        try {
            myCombinedProcessor.setBlocks(blocks);
        } catch (Exception e) {
            myRestoringCombinedScroll = false;
            LOG.warn("Base Diff: failed to refresh combined view", e);
            return;
        }
        if (scroll > 0 && scrollPane != null) {
            myRestoringCombinedScroll = true;
            myScrollStableAttempts = 0;
            myScrollGuardUntil = System.currentTimeMillis() + 5000;
            restoreCombinedScroll(scrollPane, scroll, 0);
        } else {
            myRestoringCombinedScroll = false;
        }
    }

    /** Identity of the block list: path + git status for each block, in order. */
    private static @NotNull String blockLayoutKey(@NotNull List<CombinedBlockProducer> blocks) {
        StringBuilder builder = new StringBuilder();
        for (CombinedBlockProducer block : blocks) {
            if (block.getId() instanceof CombinedPathBlockId pathId) {
                builder.append(pathId.getPath().getPath()).append(':');
                Object status = pathId.getFileStatus();
                builder.append(status == null ? "" : status.toString());
                builder.append(';');
            } else {
                builder.append(block.getId().toString()).append(';');
            }
        }
        return builder.toString();
    }

    /**
     * Swap the producer map of the platform model and call reload() without onModelReset. The viewer
     * then replaces each loaded block's DiffRequest in place, keeping block heights, scroll and the
     * current selection untouched.
     */
    private void reloadCombinedInPlace(@NotNull List<CombinedBlockProducer> blocks)
            throws ReflectiveOperationException {
        Object model = myCombinedProcessor.getClass().getMethod("getModel").invoke(myCombinedProcessor);
        java.lang.reflect.Field requests = model.getClass().getDeclaredField("_requests");
        requests.setAccessible(true);
        Map<Object, Object> fresh = new LinkedHashMap<>();
        for (CombinedBlockProducer block : blocks) {
            fresh.put(block.getId(), block);
        }
        requests.set(model, fresh);
        markLoadedEditorsForInnerRestore();
        model.getClass().getMethod("reload").invoke(model);
    }

    private void markLoadedEditorsForInnerRestore() {
        Object viewer = combinedViewer(myCombinedProcessor);
        if (!(viewer instanceof CombinedDiffViewer combinedViewer)) {
            return;
        }
        Map<?, ?> blocks = diffBlocks(combinedViewer);
        if (blocks == null) {
            return;
        }
        for (Map.Entry<?, ?> entry : blocks.entrySet()) {
            if (!(entry.getKey() instanceof CombinedPathBlockId pathId)) {
                continue;
            }
            String path = tagOf(pathId);
            if (path == null || !(entry.getValue() instanceof CombinedDiffBlock<?> block)) {
                continue;
            }
            List<Editor> editors = new ArrayList<>();
            collectBlameEditors(block.getBody(), editors);
            for (int i = 0; i < editors.size(); i++) {
                String key = innerKey(path, i, editors.size());
                if (myInnerAnchors.containsKey(key)) {
                    myInnerPendingKeys.add(key);
                    myInnerRestoreAttempts.put(key, 0);
                }
            }
        }
        if (!myInnerPendingKeys.isEmpty()) {
            LOG.info("Base Diff: preserving inner scroll for " + myInnerPendingKeys.size() + " editor(s)");
        }
    }

    /**
     * setBlocks performs asynchronous block layout, so a single restore is immediately clamped to 0.
     * Re-apply the target value after the EDT settles; retries stop once the value sticks or the
     * file anchor fallback takes over.
     */
    private void restoreCombinedScroll(@NotNull JScrollPane scrollPane, int target, int attempt) {
        if (myDisposed) {
            return;
        }
        if (attempt > 60) {
            javax.swing.JScrollBar bar = scrollPane.getVerticalScrollBar();
            int max = bar == null ? 0 : bar.getMaximum() - bar.getVisibleAmount();
            if (bar != null && target > 0 && max > 0) {
                // The rebuilt content is shorter than the old offset. Clamp to the closest valid
                // offset instead of selecting a file anchor that may itself be stale (the old
                // fallback could jump to the first file).
                int clamped = Math.min(target, max);
                bar.setValue(clamped);
                myCombinedScrollTarget = clamped;
                myRestoringCombinedScroll = false;
                myScrollGuardUntil = System.currentTimeMillis() + 2500;
                LOG.info("Base Diff: scroll restore clamped to " + clamped + " (target=" + target
                        + ", max=" + max + ")");
            } else if (target > 0 && myCombinedAnchorPath != null) {
                // The rebuild never reached the old offset; keep the reading file instead of
                // snapping back to the first one.
                LOG.info("Base Diff: scroll restore fell back to " + myCombinedAnchorPath);
                myRestoringCombinedScroll = false;
                myScrollGuardUntil = System.currentTimeMillis() + 2500;
                scrollToFileInCombined(myCombinedAnchorPath);
            } else {
                LOG.info("Base Diff: scroll restore gave up, target=" + target + ", anchor=null, max=" + max);
                myRestoringCombinedScroll = false;
            }
            return;
        }
        myCombinedScrollAlarm.cancelAllRequests();
        myCombinedScrollAlarm.addRequest(() -> {
            if (myDisposed) {
                return;
            }
            javax.swing.JScrollBar bar = scrollPane.getVerticalScrollBar();
            if (bar == null) {
                return;
            }
            int effective = Math.min(target, Math.max(0, bar.getMaximum() - bar.getVisibleAmount()));
            if (bar.getValue() != effective) {
                bar.setValue(effective);
            }
            boolean stable = bar.getValue() == effective
                    && bar.getMaximum() - bar.getVisibleAmount() >= target;
            if (stable) {
                myScrollStableAttempts++;
                if (myScrollStableAttempts == 1) {
                    LOG.info("Base Diff: scroll restored to " + target + " after " + attempt + " attempt(s)");
                }
                // Keep verifying for a while: async block layout may shrink the content later and
                // clamp the value back to 0 even though it matched once.
                if (myScrollStableAttempts >= 10) {
                    myCombinedScrollTarget = target;
                    myRestoringCombinedScroll = false;
                    myScrollGuardUntil = System.currentTimeMillis() + 2500;
                    LOG.info("Base Diff: scroll stable at " + target);
                    return;
                }
            } else {
                if (myScrollStableAttempts > 0) {
                    LOG.info("Base Diff: scroll drifted to " + bar.getValue() + " (target=" + target
                            + "), re-applying");
                }
                myScrollStableAttempts = 0;
            }
            // Keep retrying: new blocks grow their preferred height after the first layout pass,
            // and an early setValue is clamped to the old maximum.
            restoreCombinedScroll(scrollPane, target, attempt + 1);
        }, attempt == 0 ? 40 : 120);
    }

    /** The scroll pane that actually owns the continuous view; prefer the viewer's own field. */
    private @Nullable JScrollPane combinedScrollPane() {
        if (myCombinedPane != null && myCombinedPane.getVerticalScrollBar() != null) {
            return myCombinedPane;
        }
        if (myCombinedProcessor == null) {
            return null;
        }
        Object viewer = combinedViewer(myCombinedProcessor);
        if (viewer instanceof CombinedDiffViewer combinedViewer) {
            try {
                java.lang.reflect.Field field = combinedViewer.getClass().getDeclaredField("scrollPane");
                field.setAccessible(true);
                if (field.get(combinedViewer) instanceof JScrollPane pane) {
                    return pane;
                }
            } catch (ReflectiveOperationException e) {
                LOG.info("Base Diff: viewer scrollPane field unavailable: " + e);
            }
            return findScrollPane(combinedViewer.getComponent());
        }
        return findScrollPane(myCombinedProcessor.getComponent());
    }

    private static @Nullable JScrollPane findScrollPane(@Nullable Component component) {
        if (component instanceof JScrollPane pane) {
            return pane;
        }
        if (component instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                JScrollPane found = findScrollPane(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private void disposeCombined() {
        if (myCombinedProcessor == null) {
            return;
        }
        String anchor = currentCombinedPath();
        if (anchor != null) {
            myCombinedAnchorPath = anchor;
            schedulePersistPosition();
        }
        LOG.info("Base Diff: disposing continuous view, anchor=" + anchor
                + ", scrollTarget=" + myCombinedScrollTarget);
        myRestoringCombinedScroll = false;
        myCombinedScrollAlarm.cancelAllRequests();
        try {
            myDiffHolder.remove(myCombinedProcessor.getComponent());
            Disposer.dispose(myCombinedProcessor.getDisposable());
        } catch (Exception e) {
            LOG.warn("Base Diff: failed to dispose combined viewer", e);
        }
        myBlameTimer.stop();
        closeBlameProviders();
        myCombinedPane = null;
        myCombinedProcessor = null;
        myCombinedSignature = null;
        myAllFilesButton.setText("重新加载");
        myAllFilesButton.setToolTipText("从第一个文件重新加载连续滚动视图");
    }

    /**
     * DevEco Studio 261 exposes createProcessor(String); Android Studio 262 changed it to
     * createProcessor(String, List, List). Reflection keeps one artifact working on both.
     */
    private @Nullable CombinedDiffComponentProcessor createCombinedProcessor(@NotNull CombinedDiffManagerImpl manager) {
        try {
            java.lang.reflect.Method method = manager.getClass().getMethod("createProcessor", String.class);
            return (CombinedDiffComponentProcessor) method.invoke(manager, "Base Diff");
        } catch (NoSuchMethodException ignored) {
            // 262 path below
        } catch (ReflectiveOperationException e) {
            LOG.warn("Base Diff: 全部同屏 API 不可用", e);
            return null;
        }
        try {
            java.lang.reflect.Method method = manager.getClass().getMethod(
                    "createProcessor", String.class, List.class, List.class);
            return (CombinedDiffComponentProcessor) method.invoke(manager, "Base Diff", List.of(), List.of());
        } catch (ReflectiveOperationException e) {
            LOG.warn("Base Diff: 全部同屏 API 不可用", e);
            return null;
        }
    }

    private @NotNull DiffRequestProducer createProducer(@NotNull Change change,
                                                        @NotNull String relPath,
                                                        boolean includeWorkingTree) {
        return new DiffRequestProducer() {
            @Override
            public String getName() {
                return relPath;
            }

            @Override
            public DiffRequest process(@NotNull UserDataHolder context, @NotNull ProgressIndicator indicator)
                    throws DiffRequestProducerException {
                try {
                    DiffRequest request = createHighlightedRequest(change, includeWorkingTree, indicator);
                    if (request == null) {
                        throw new DiffRequestProducerException("No diff available for " + relPath);
                    }
                    return request;
                } catch (ProcessCanceledException e) {
                    throw e;
                } catch (Exception e) {
                    throw new DiffRequestProducerException(e);
                }
            }
        };
    }

    private void openDiffChainWindow(@Nullable Change anchor) {
        if (mySnapshot == null || mySnapshot.status != BaseDiffService.Status.READY || mySnapshot.changes.isEmpty()) {
            return;
        }
        boolean includeWorkingTree = mySnapshot.includeWorkingTree;
        List<DiffRequestProducer> producers = new ArrayList<>();
        int selectedIndex = 0;
        for (Change change : mySnapshot.changes) {
            String relPath = BaseDiffService.getChangePath(change, mySnapshot.repoPath);
            DiffRequestProducer producer = createProducer(change, relPath, includeWorkingTree);
            if (anchor != null && anchor == change) {
                selectedIndex = producers.size();
            }
            producers.add(producer);
        }
        if (producers.isEmpty()) {
            return;
        }
        DiffManager.getInstance().showDiff(myProject, SimpleDiffRequestChain.fromProducers(producers, selectedIndex),
                DiffDialogHints.DEFAULT);
    }

    /**
     * Creating a Document touches editor internals, so do it on the EDT. Registering the change
     * listener in the same block also avoids a background-thread threading assertion.
     */
    private @NotNull DocumentContent createEditableContent(@NotNull String text,
                                                          @NotNull FileType fileType,
                                                          @NotNull VirtualFile file) {
        AtomicReference<DocumentContent> result = new AtomicReference<>();
        Runnable create = () -> {
            if (myDisposed) {
                return;
            }
            DocumentContent content = DiffContentFactory.getInstance().createEditable(myProject, text, fileType);
            result.set(content);
            attachEditableListener(content.getDocument(), file);
        };
        if (ApplicationManager.getApplication().isDispatchThread()) {
            create.run();
        } else {
            ApplicationManager.getApplication().invokeAndWait(create, ModalityState.any());
        }
        DocumentContent content = result.get();
        if (content == null) {
            // Panel disposed while the request was being built; fall back to a read-only content.
            return DiffContentFactory.getInstance().create(myProject, text, fileType);
        }
        return content;
    }

    private void attachEditableListener(@NotNull Document document, @NotNull VirtualFile file) {
        LOG.info("Base Diff: attaching editor listener to " + file.getName());
        myEditableDocuments.add(document);
        myEditableFiles.put(document, file);
        document.addDocumentListener(new DocumentListener() {
            @Override
            public void documentChanged(@NotNull com.intellij.openapi.editor.event.DocumentEvent event) {
                recordUndo(document, event);
                if (myDisposed || mySuppressEditableSave) {
                    return;
                }
                LOG.info("Base Diff: editable document changed, file=" + file.getName());
                myPendingEdits.put(file, document);
                scheduleEditorMirror(document, file);
                myEditableAlarm.cancelAllRequests();
                int delay = FileEditorManager.getInstance(myProject).isFileOpen(file) ? 900 : 300;
                myEditableAlarm.addRequest(() -> flushEditableDocuments(), delay);
            }
        }, this);
    }

    private void scheduleEditorMirror(@NotNull Document document, @NotNull VirtualFile file) {
        myMirrorDocument = document;
        myMirrorFile = file;
        myMirrorAlarm.cancelAllRequests();
        myMirrorAlarm.addRequest(() -> {
            Document source = myMirrorDocument;
            VirtualFile target = myMirrorFile;
            if (source != null && target != null) {
                mirrorToEditor(source, target);
            }
        }, 150);
    }

    /**
     * Copy a Base Diff edit into the real file document so the normal editor shows it immediately.
     * The diff document remains the rendered source; this is a one-way mirror that also makes the
     * change undoable in the normal editor.
     */
    private void mirrorToEditor(@NotNull Document source, @NotNull VirtualFile file) {
        if (myDisposed || myMirroringToEditor || mySuppressEditableSave
                || !FileEditorManager.getInstance(myProject).isFileOpen(file)) {
            return;
        }
        Document real = ApplicationManager.getApplication().runReadAction(
                (com.intellij.openapi.util.Computable<Document>)
                        () -> FileDocumentManager.getInstance().getDocument(file));
        if (real == null || real == source || real.getText().equals(source.getText())) {
            return;
        }
        // The normal editor is authoritative if it changed after the diff document (its live sync
        // will update the diff shortly); never overwrite newer user input.
        if (real.getModificationStamp() > source.getModificationStamp()) {
            return;
        }
        List<Editor> editors = new ArrayList<>(List.of(EditorFactory.getInstance().getEditors(real, myProject)));
        int[] carets = new int[editors.size()];
        for (int i = 0; i < editors.size(); i++) {
            carets[i] = editors.get(i).getCaretModel().getOffset();
        }
        myMirroringToEditor = true;
        mySuppressEditableSave = true;
        try {
            String text = source.getText();
            WriteCommandAction.runWriteCommandAction(myProject, () -> replaceMinimalRange(real, text));
        } catch (Exception e) {
            LOG.warn("Base Diff: failed to mirror edit to editor for " + file.getPath(), e);
        } finally {
            mySuppressEditableSave = false;
            myMirroringToEditor = false;
        }
        for (int i = 0; i < editors.size(); i++) {
            try {
                int offset = Math.min(carets[i], real.getTextLength());
                editors.get(i).getCaretModel().moveToOffset(offset);
            } catch (Exception ignored) {
                // The editor may have been closed while we mirrored.
            }
        }
        showTransientStatus("已同步到编辑器");
    }

    /**
     * Auto-save. With an open editor we mirror first and save that document; otherwise Base Diff
     * writes the working-tree file directly (300ms debounce).
     */
    private void flushEditableDocuments() {
        if (myDisposed || myPendingEdits.isEmpty()) {
            return;
        }
        LOG.info("Base Diff: flushing " + myPendingEdits.size() + " edited document(s)");
        Map<VirtualFile, Document> pending = new HashMap<>(myPendingEdits);
        myPendingEdits.clear();
        int saved = 0;
        for (Map.Entry<VirtualFile, Document> entry : pending.entrySet()) {
            VirtualFile file = entry.getKey();
            Document document = entry.getValue();
            if (!file.isValid() || file.isDirectory()) {
                continue;
            }
            try {
                String text = document.getText();
                boolean editorOpen = FileEditorManager.getInstance(myProject).isFileOpen(file);
                Document realDocument = ApplicationManager.getApplication().runReadAction(
                        (com.intellij.openapi.util.Computable<Document>)
                                () -> FileDocumentManager.getInstance().getDocument(file));
                WriteCommandAction.runWriteCommandAction(myProject, () -> {
                    try {
                        if (editorOpen && realDocument != null && realDocument != document) {
                            long diffStamp = document.getModificationStamp();
                            long realStamp = realDocument.getModificationStamp();
                            if (diffStamp > realStamp) {
                                if (!text.equals(realDocument.getText())) {
                                    replaceMinimalRange(realDocument, text);
                                }
                            } else if (realStamp > diffStamp) {
                                // The normal editor changed after the diff document; take its content.
                                String liveText = realDocument.getText();
                                mySuppressEditableSave = true;
                                try {
                                    replaceMinimalRange(document, liveText);
                                    clearUndoHistory(document);
                                } finally {
                                    mySuppressEditableSave = false;
                                }
                            }
                            FileDocumentManager.getInstance().saveDocument(realDocument);
                        } else {
                            file.setBinaryContent(text.getBytes(file.getCharset()));
                        }
                    } catch (Exception e) {
                        LOG.warn("Base Diff: failed to save " + file.getPath(), e);
                    }
                });
                saved++;
            } catch (Exception e) {
                LOG.warn("Base Diff: failed to save " + file.getPath(), e);
            }
        }
        if (saved > 0) {
            showTransientStatus("已保存");
        }
    }

    // ---------------------------------------------------------------- branch pickers

    private void chooseBranch(boolean base) {
        GitRepository repo = myService.getSelectedRepo();
        if (repo == null) {
            Messages.showInfoMessage(myProject, "没有检测到 Git 仓库", "Base Diff");
            return;
        }
        String current = myService.getBranchName(repo);
        String selected = base ? myService.getBaseBranchName(repo) : myService.getTargetBranchName(repo);
        JButton anchor = base ? myBaseBranchButton : myTargetBranchButton;
        BranchPickerPopup.show(myProject, anchor,
                base ? "选择基准分支" : "选择目标分支（当前分支可编辑）",
                myService.getBranchNames(repo), selected, current,
                branch -> {
                    if (base) {
                        myService.setBaseBranch(repo, branch);
                    } else {
                        myService.setTargetBranch(repo, branch);
                    }
                });
    }

    // ---------------------------------------------------------------- helpers

    private @Nullable ChangeItem getSelectedItem() {
        TreePath path = myTree.getSelectionPath();
        if (path == null) {
            return null;
        }
        Object userObject = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        return userObject instanceof ChangeItem ? (ChangeItem) userObject : null;
    }

    private @Nullable String getSelectedPath() {
        ChangeItem item = getSelectedItem();
        return item == null ? null : item.relPath;
    }

    private void selectFirstLeaf() {
        for (int row = 0; row < myTree.getRowCount(); row++) {
            TreePath path = myTree.getPathForRow(row);
            if (path == null) {
                continue;
            }
            Object userObject = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            if (userObject instanceof ChangeItem) {
                myTree.setSelectionPath(path);
                myTree.scrollPathToVisible(path);
                return;
            }
        }
    }

    private void selectLeafByPath(@NotNull String relativePath) {
        for (int row = 0; row < myTree.getRowCount(); row++) {
            TreePath path = myTree.getPathForRow(row);
            if (path == null) {
                continue;
            }
            Object userObject = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            if (userObject instanceof ChangeItem && ((ChangeItem) userObject).relPath.equals(relativePath)) {
                myTree.setSelectionPath(path);
                myTree.scrollPathToVisible(path);
                return;
            }
        }
    }

    private static @NotNull String parentPath(@NotNull String path) {
        int index = path.lastIndexOf('/');
        return index < 0 ? "" : path.substring(0, index);
    }

    private static @NotNull String truncate(@NotNull String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }

    private static @NotNull String toHtml(@NotNull String message) {
        String escaped = message.replace("&", "&amp;").replace("<br>", "\n")
                .replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
        return "<html><div style=\"text-align:center;color:gray;\">" + escaped + "</div></html>";
    }

    @Override
    public void dispose() {
        // Persist edits that are still waiting inside the debounce window.
        if (!myDisposed && !myPendingEdits.isEmpty()) {
            flushEditableDocuments();
        }
        myDisposed = true;
        Toolkit.getDefaultToolkit().removeAWTEventListener(myMouseNavListener);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(myUndoKeyDispatcher);
        disposeCombined();
        if (myCombinedAnchorPath != null && mySnapshot != null && mySnapshot.repoPath != null) {
            myService.setLastFile(mySnapshot.repoPath, myCombinedAnchorPath);
        }
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(myEscKeyDispatcher);
        if (myRootWindow != null) {
            myRootWindow.removeWindowStateListener(myWindowStateListener);
            myRootWindow = null;
        }
        myEditableAlarm.cancelAllRequests();
        myFilterAlarm.cancelAllRequests();
        myLiveAlarm.cancelAllRequests();
        myDrawerAlarm.cancelAllRequests();
        myMirrorAlarm.cancelAllRequests();
        myStatusAlarm.cancelAllRequests();
        myCombinedScrollAlarm.cancelAllRequests();
        myPositionAlarm.cancelAllRequests();
        myCollapseAlarm.cancelAllRequests();
        myBlameTimer.stop();
        myPendingEdits.clear();
    }

    // ---------------------------------------------------------------- items

    private static final class DirNode {
        final String path;
        final String name;

        DirNode(@NotNull String path, @NotNull String name) {
            this.path = path;
            this.name = name;
        }
    }

    private static final class ChangeItem {
        final Change change;
        final String relPath;
        final String name;
        final BaseDiffService.LineStats stats;
        final boolean fullPath;

        ChangeItem(@NotNull Change change, @NotNull String relPath, @Nullable BaseDiffService.LineStats stats) {
            this(change, relPath, stats, false);
        }

        ChangeItem(@NotNull Change change, @NotNull String relPath,
                   @Nullable BaseDiffService.LineStats stats, boolean fullPath) {
            this.change = change;
            this.relPath = relPath;
            int slash = relPath.lastIndexOf('/');
            this.name = slash < 0 ? relPath : relPath.substring(slash + 1);
            this.stats = stats;
            this.fullPath = fullPath;
        }
    }

    private static final class ChangeTreeRenderer extends ColoredTreeCellRenderer {
        @Override
        public void customizeCellRenderer(@NotNull JTree tree,
                                          Object value,
                                          boolean selected,
                                          boolean expanded,
                                          boolean leaf,
                                          int row,
                                          boolean hasFocus) {
            if (!(value instanceof DefaultMutableTreeNode)) {
                return;
            }
            Object userObject = ((DefaultMutableTreeNode) value).getUserObject();
            if (userObject instanceof DirNode) {
                DirNode dir = (DirNode) userObject;
                setIcon(com.intellij.icons.AllIcons.Nodes.Folder);
                append(dir.name, SimpleTextAttributes.REGULAR_ATTRIBUTES);
            } else if (userObject instanceof ChangeItem) {
                ChangeItem item = (ChangeItem) userObject;
                java.awt.Color color = item.change.getFileStatus() == null ? null : item.change.getFileStatus().getColor();
                SimpleTextAttributes statusAttributes = color == null
                        ? SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES
                        : new SimpleTextAttributes(SimpleTextAttributes.STYLE_BOLD, color);
                append(BaseDiffService.statusLetter(item.change.getFileStatus()) + "  ", statusAttributes);
                append(item.fullPath ? item.relPath : item.name, SimpleTextAttributes.REGULAR_ATTRIBUTES);
                if (item.stats != null && (item.stats.added > 0 || item.stats.deleted > 0)) {
                    append("  +" + item.stats.added + " -" + item.stats.deleted,
                            SimpleTextAttributes.GRAYED_SMALL_ATTRIBUTES);
                }
                setToolTipText(item.relPath);
            }
        }
    }
}
