/*
 * Copyright 2010 Guy Mahieu
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.clarent.ivyidea;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.PlatformDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.MessageDialogBuilder;
import org.clarent.ivyidea.config.IvyIdeaConfigHelper;
import org.clarent.ivyidea.intellij.IntellijUtils;
import org.clarent.ivyidea.intellij.model.IntellijModuleWrapper;
import org.clarent.ivyidea.intellij.model.ProjectLibraries;
import org.clarent.ivyidea.intellij.task.IvyIdeaBackgroundTask;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;

/**
 * Action to remove all libraries that IvyIDEA created.
 *
 * @author Guy Mahieu
 */
public class RemoveAllIvyIdeaModuleLibrariesAction extends AnAction {

    public void actionPerformed(AnActionEvent e) {
        final Project project = PlatformDataKeys.PROJECT.getData(e.getDataContext());
        if (project == null || !confirm(project)) {
            return;
        }
        // before the libraries that it may depend on are removed
        IvyIdeaConfigHelper.decideUseProjectLibraries(project);
        ProgressManager.getInstance().run(new IvyIdeaBackgroundTask(e) {
            public void run(@NotNull final ProgressIndicator indicator) {
                final Module[] facet = IntellijUtils.getAllModulesWithIvyIdeaFacet(project);
                indicator.setIndeterminate(false);
                for (final Module module : facet) {
                    indicator.setText2("Removing for module " + module.getName());
                    // without dependencies, a module update removes all the IvyIDEA libraries of the module
                    ApplicationManager.getApplication().invokeAndWait(() -> ApplicationManager.getApplication().runWriteAction(() -> {
                        try (IntellijModuleWrapper moduleWrapper = IntellijModuleWrapper.forModule(module)) {
                            moduleWrapper.updateDependencies(Collections.emptyList());
                        }
                    }), ModalityState.nonModal());
                }
                ApplicationManager.getApplication().invokeAndWait(() -> ApplicationManager.getApplication().runWriteAction(
                        () -> ProjectLibraries.deleteAllUnused(project)), ModalityState.nonModal());
            }
        });
    }

    /**
     * Asks whether to remove the libraries, as the action is easily chosen instead of "Resolve for All Modules", just
     * above it in the menu.
     */
    private static boolean confirm(Project project) {
        final int moduleCount = IntellijUtils.getAllModulesWithIvyIdeaFacet(project).length;
        final String modules = moduleCount + (moduleCount == 1 ? " module" : " modules");
        return MessageDialogBuilder.okCancel("Remove All Resolved Libraries",
                        "Remove the resolved libraries of " + modules + "?\nResolve again to restore them.")
                .yesText("Remove")
                .asWarning()
                .ask(project);
    }

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

}
