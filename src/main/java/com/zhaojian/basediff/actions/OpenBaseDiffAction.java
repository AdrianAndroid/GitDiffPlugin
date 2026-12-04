package com.zhaojian.basediff.actions;

import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.zhaojian.basediff.BaseDiffService;
import org.jetbrains.annotations.NotNull;

public final class OpenBaseDiffAction extends DumbAwareAction {

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        if (project == null) {
            return;
        }
        ToolWindow window = ToolWindowManager.getInstance(project).getToolWindow("BaseDiff");
        if (window != null) {
            window.show();
        }
        project.getService(BaseDiffService.class).requestRefresh(true);
    }
}
