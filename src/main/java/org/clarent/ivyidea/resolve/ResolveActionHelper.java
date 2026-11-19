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

package org.clarent.ivyidea.resolve;

import com.intellij.execution.ui.ConsoleView;
import com.intellij.execution.ui.ConsoleViewContentType;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import org.clarent.ivyidea.config.IvyIdeaConfigHelper;
import org.clarent.ivyidea.exception.IvyFileReadException;
import org.clarent.ivyidea.exception.IvySettingsFileReadException;
import org.clarent.ivyidea.exception.IvySettingsNotFoundException;
import org.clarent.ivyidea.intellij.IntellijUtils;
import org.clarent.ivyidea.intellij.IvyIdeaNotifications;
import org.clarent.ivyidea.intellij.editor.IvyFileProperties;
import org.clarent.ivyidea.intellij.facet.config.IvyIdeaFacetConfiguration;
import org.clarent.ivyidea.intellij.model.IntellijModuleWrapper;
import org.clarent.ivyidea.intellij.model.ProjectLibraries;
import org.clarent.ivyidea.intellij.task.IvyIdeaResolveBackgroundTask;
import org.clarent.ivyidea.intellij.task.ResolveResult;
import org.clarent.ivyidea.ivy.IvyManager;
import org.clarent.ivyidea.resolve.dependency.ResolvedDependency;
import org.clarent.ivyidea.resolve.problem.ResolveProblem;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public class ResolveActionHelper {
    /**
     * Resolves the Ivy dependencies for the given Project.
     *
     * @param project     Mandatory: the Project to resolve for.
     * @param taskText    Optional: the text to show for this tasks' progress.
     */
    public static void resolveForProject(Project project, String taskText) {
        resolveForProject(project, taskText, true, null);
    }

    /**
     * Resolves the Ivy dependencies for the given Project.
     *
     * @param project       Mandatory: the Project to resolve for.
     * @param taskText      Optional: the text to show for this tasks' progress.
     * @param notifySuccess false to only show a notification when the resolve finds problems, for resolves the user
     *                      didn't start
     * @param doneListener  Optional: called on the event dispatch thread when the resolve is done, with how it ended.
     *                      It is not called when there is no project to resolve for.
     */
    public static void resolveForProject(Project project, String taskText, boolean notifySuccess, @Nullable Consumer<ResolveResult> doneListener) {
        if (project == null) {
            return;
        }
        if (taskText == null) {
            taskText = "resolve for project " + project.getName();
        }

        FileDocumentManager.getInstance().saveAllDocuments();
        IvyIdeaConfigHelper.decideUseProjectLibraries(project);
        final ResolveAllModulesListener listener = project.getMessageBus().syncPublisher(ResolveAllModulesListener.TOPIC);
        final AtomicReference<ResolveSummary> summary = new AtomicReference<>();
        final Consumer<ResolveResult> notifyDone = result -> {
            notifyFinished(project, result, summary.get(), notifySuccess);
            listener.resolveFinished(result);
            if (doneListener != null) {
                doneListener.accept(result);
            }
        };
        listener.resolveStarted();
        ProgressManager.getInstance().run(new IvyIdeaResolveBackgroundTask(project, taskText, notifyDone) {
            public void doResolve(@NotNull ProgressIndicator indicator) throws IvySettingsNotFoundException, IvyFileReadException, IvySettingsFileReadException {
                final long start = System.nanoTime();
                clearConsole(project);

                indicator.setText2("Loading IvyIDEA modules");
                final IvyManager ivyManager = IvyManager.forProject(project);

                final List<Module> modules = Arrays.asList(IntellijUtils.getAllModulesWithIvyIdeaFacet(project));
                final ModulesResolver modulesResolver = new ModulesResolver(project, ivyManager, indicator);
                final List<IntellijDependencyResolver> resolvers = IvyIdeaConfigHelper.isResolveInParallel(project)
                        ? modulesResolver.resolveInParallel(modules)
                        : modulesResolver.resolveOneByOne(modules);
                // the editor shows the values of the Ivy properties in the ivy files
                IvyFileProperties.getInstance(project).update(ivyManager.getConfiguredSettings());
                if (indicator.isCanceled()) {
                    return;
                }

                for (IntellijDependencyResolver resolver : resolvers) {
                    Module module = resolver.getModule();
                    updateIntellijModel(module, resolver.getDependencies(), ivyManager.getWorkspaceModules());
                    reportProblems(module, resolver.getProblems());
                }
                summary.set(ResolveSummary.of(resolvers, elapsedMillis(start)));
                // after the module updates, which are queued before it
                ApplicationManager.getApplication().invokeLater(() -> ApplicationManager.getApplication().runWriteAction(
                        () -> ProjectLibraries.deleteAllUnused(project)), project.getDisposed());
            }
        });
    }

    /**
     * Resolves the Ivy dependencies for the given Module.
     *
     * @param module      Mandatory: the Module to resolve for.
     * @param taskText    Optional: the text to show for this tasks' progress.
     */
    public static void resolveForModule(Module module, String taskText) {
        if (module == null) {
            return;
        }
        if (taskText == null) {
            taskText = "resolve for module " + module.getName();
        }

        FileDocumentManager.getInstance().saveAllDocuments();
        Project project = module.getProject();
        IvyIdeaConfigHelper.decideUseProjectLibraries(project);
        final AtomicReference<ResolveSummary> summary = new AtomicReference<>();
        final Consumer<ResolveResult> notifyDone = result -> notifyFinished(project, result, summary.get(), true);
        ProgressManager.getInstance().run(new IvyIdeaResolveBackgroundTask(project, taskText, notifyDone) {
            public void doResolve(@NotNull ProgressIndicator progressIndicator) throws IvySettingsNotFoundException, IvyFileReadException, IvySettingsFileReadException {
                final long start = System.nanoTime();
                clearConsole(project);

                progressIndicator.setText2("Loading IvyIDEA modules");
                final IvyManager ivyManager = IvyManager.forProject(project);
                final List<IntellijDependencyResolver> resolvers = new ModulesResolver(project, ivyManager, progressIndicator)
                        .resolveOneByOne(Collections.singletonList(module));
                // the editor shows the values of the Ivy properties in the ivy files
                IvyFileProperties.getInstance(project).update(ivyManager.getConfiguredSettings());
                if (resolvers.isEmpty()) {
                    // the module is disposed, so it was skipped
                    return;
                }
                final IntellijDependencyResolver resolver = resolvers.get(0);
                updateIntellijModel(module, resolver.getDependencies(), ivyManager.getWorkspaceModules());
                reportProblems(module, resolver.getProblems());
                summary.set(ResolveSummary.of(resolvers, elapsedMillis(start)));
            }
        });
    }

    private static long elapsedMillis(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }

    private static void notifyFinished(Project project, ResolveResult result, @Nullable ResolveSummary summary, boolean notifySuccess) {
        // a failed resolve already shows an error dialog, and a cancelled one was cancelled by the user
        if (result == ResolveResult.SUCCEEDED && summary != null) {
            IvyIdeaNotifications.resolveFinished(project, summary, notifySuccess);
        }
    }

    public static void updateIntellijModel(final Module module, final List<ResolvedDependency> dependencies, final Collection<Module> workspaceModules) {
        ApplicationManager.getApplication().invokeLater(() -> ApplicationManager.getApplication().runWriteAction(() -> {
            try (IntellijModuleWrapper moduleWrapper = IntellijModuleWrapper.forModule(module)) {
                moduleWrapper.updateDependencies(dependencies, workspaceModules);
            }
        }), module.getDisposed());
    }

    public static void printWarning(final Project project, final String message) {
        ApplicationManager.getApplication().invokeLater(() ->
                IntellijUtils.getConsoleView(project).print(message + '\n', ConsoleViewContentType.LOG_WARNING_OUTPUT), project.getDisposed());
    }

    public static void clearConsole(final Project project) {
        ApplicationManager.getApplication().invokeLater(() -> IntellijUtils.getConsoleView(project).clear(), project.getDisposed());
    }

    public static void reportProblems(final Module module, final List<ResolveProblem> problems) {
        ApplicationManager.getApplication().invokeLater(() -> {
            final IvyIdeaFacetConfiguration ivyIdeaFacetConfiguration = IvyIdeaFacetConfiguration.getInstance(module);
            if (ivyIdeaFacetConfiguration == null) {
                throw new RuntimeException("Internal error: module " + module.getName() + " does not seem to be have an IvyIDEA facet, but was included in the resolve process anyway.");
            }
            final ConsoleView consoleView = IntellijUtils.getConsoleView(module.getProject());
            String configsForModule;
            if (ivyIdeaFacetConfiguration.isOnlyResolveSelectedConfigs()) {
                final Set<String> configs = ivyIdeaFacetConfiguration.getConfigsToResolve();
                if (configs == null || configs.isEmpty()) {
                    configsForModule = "[No configurations selected!]";
                } else {
                    configsForModule = configs.toString();
                }
            } else {
                configsForModule = "[All configurations]";
            }
            if (problems.isEmpty()) {
                consoleView.print("No problems detected during resolve for module '" + module.getName() + "' " + configsForModule + ".\n", ConsoleViewContentType.NORMAL_OUTPUT);
            } else {
                consoleView.print("Problems for module '" + module.getName() + " " + configsForModule + "':" + '\n', ConsoleViewContentType.NORMAL_OUTPUT);
                for (ResolveProblem resolveProblem : problems) {
                    consoleView.print("\t" + resolveProblem.toString() + '\n', ConsoleViewContentType.ERROR_OUTPUT);
                }
                // Make sure the tool window becomes visible if there were problems
                IntellijUtils.getToolWindow(module.getProject()).show(null);
            }
        }, module.getDisposed());
    }
}
