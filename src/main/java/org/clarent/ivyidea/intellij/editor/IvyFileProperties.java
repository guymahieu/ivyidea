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

package org.clarent.ivyidea.intellij.editor;

import com.intellij.codeInsight.folding.CodeFoldingManager;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.FoldRegion;
import com.intellij.openapi.editor.FoldingModel;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.TextEditor;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiDocumentManager;
import org.apache.ivy.core.settings.IvySettings;
import org.apache.ivy.core.settings.IvyVariableContainer;
import org.clarent.ivyidea.config.IvyIdeaConfigHelper;
import org.clarent.ivyidea.exception.IvyIdeaException;
import org.clarent.ivyidea.intellij.IntellijUtils;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The values of the Ivy properties of the IvyIDEA modules, which the editor shows in place of the references to them
 * in their ivy files. Loading them means loading the Ivy settings, which can come from a URL, so this happens in the
 * background, or during a resolve, which loads the settings anyway.
 */
@Service(Service.Level.PROJECT)
public final class IvyFileProperties {

    private static final Logger LOGGER = Logger.getInstance(IvyFileProperties.class);

    private static final class Entry {
        // the settings and properties files the variables were loaded from, see createKey
        final List<Object> key;
        // null when the settings couldn't be loaded
        @Nullable
        final IvyVariableContainer variables;

        Entry(List<Object> key, @Nullable IvyVariableContainer variables) {
            this.key = key;
            this.variables = variables;
        }
    }

    private final Project project;
    private final Map<Module, Entry> entries = new ConcurrentHashMap<>();
    private final Set<Module> loading = ConcurrentHashMap.newKeySet();

    public IvyFileProperties(Project project) {
        this.project = project;
    }

    public static IvyFileProperties getInstance(Project project) {
        return project.getService(IvyFileProperties.class);
    }

    /**
     * Returns the Ivy variables of the given module, or {@code null} if they aren't known yet or can't be loaded.
     * When the settings or properties files changed since they were loaded, this returns the old variables and loads
     * them again in the background; the folding of the open ivy file is updated when they are loaded.
     */
    @Nullable
    public IvyVariableContainer getVariables(Module module) {
        final List<Object> key = createKey(module);
        if (key == null) {
            return null;
        }
        final Entry entry = entries.get(module);
        if (entry == null || !entry.key.equals(key)) {
            loadInBackground(module, key);
        }
        return entry == null ? null : entry.variables;
    }

    /**
     * Keeps the variables of the given settings, which a resolve configured for each module, so opening their ivy
     * files doesn't need to load the settings again.
     */
    public void update(Map<Module, IvySettings> settingsByModule) {
        for (Map.Entry<Module, IvySettings> entry : settingsByModule.entrySet()) {
            final List<Object> key = createKey(entry.getKey());
            if (key != null) {
                put(entry.getKey(), key, (IvyVariableContainer) entry.getValue().getVariableContainer().clone());
            }
        }
    }

    private void put(Module module, List<Object> key, @Nullable IvyVariableContainer variables) {
        entries.keySet().removeIf(Module::isDisposed);
        entries.put(module, new Entry(key, variables));
    }

    private void loadInBackground(Module module, List<Object> key) {
        if (!loading.add(module)) {
            return;
        }
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                if (module.isDisposed()) {
                    return;
                }
                IvyVariableContainer variables = null;
                try {
                    final IvySettings settings = IvyIdeaConfigHelper.createConfiguredIvySettings(module,
                            IvyIdeaConfigHelper.getIvySettingsFile(module), IvyIdeaConfigHelper.getIvyProperties(module));
                    variables = settings.getVariableContainer();
                } catch (IvyIdeaException | RuntimeException e) {
                    // a resolve reports the problem
                    LOGGER.debug("Could not load the Ivy properties of module " + module.getName(), e);
                }
                put(module, key, variables);
                if (variables != null) {
                    // updating the folding commits the document, which needs a write-safe context
                    ApplicationManager.getApplication().invokeLater(() -> updateFolding(module), ModalityState.nonModal(), project.getDisposed());
                }
            } finally {
                loading.remove(module);
            }
        });
    }

    /**
     * Updates the folding of the open ivy file of the given module, with the property references collapsed if they
     * are folded by default: the editor only collapses new regions by itself while it opens the file.
     */
    private void updateFolding(Module module) {
        if (module.isDisposed()) {
            return;
        }
        for (FileEditor fileEditor : FileEditorManager.getInstance(project).getAllEditors()) {
            if (!(fileEditor instanceof TextEditor) || !module.equals(IntellijUtils.findModuleOfIvyFile(fileEditor.getFile(), project))) {
                continue;
            }
            final Editor editor = ((TextEditor) fileEditor).getEditor();
            final Document document = editor.getDocument();
            if (!PsiDocumentManager.getInstance(project).isCommitted(document)) {
                continue; // the folding is updated after the commit
            }
            CodeFoldingManager.getInstance(project).updateFoldRegions(editor);
            if (!IvyIdeaFoldingSettings.getInstance().isCollapsePropertyReferences()) {
                continue;
            }
            final FoldingModel foldingModel = editor.getFoldingModel();
            foldingModel.runBatchFoldingOperation(() -> {
                for (FoldRegion region : foldingModel.getAllFoldRegions()) {
                    if (region.isExpanded() && IvyFilePropertyFoldingBuilder.isPropertyReference(
                            document.getText(region.getTextRange()), region.getPlaceholderText())) {
                        region.setExpanded(false);
                    }
                }
            });
        }
    }

    /**
     * Returns what the variables of the given module are loaded from: the settings file and the properties files,
     * with the times the local ones were last modified. Returns {@code null} if the settings of the module can't be
     * determined.
     */
    @Nullable
    private static List<Object> createKey(Module module) {
        if (module.isDisposed()) {
            return null;
        }
        try {
            final List<Object> key = new ArrayList<>();
            final String settingsFile = IvyIdeaConfigHelper.getIvySettingsFile(module);
            key.add(settingsFile);
            if (settingsFile != null && !IvyIdeaConfigHelper.isSettingsUrl(settingsFile) && !settingsFile.startsWith("file://")) {
                key.add(new File(settingsFile).lastModified());
            }
            for (String propertiesFile : IvyIdeaConfigHelper.getPropertiesFiles(module)) {
                key.add(propertiesFile);
                key.add(propertiesFile == null ? 0L : new File(propertiesFile).lastModified());
            }
            return key;
        } catch (IvyIdeaException | RuntimeException e) {
            return null;
        }
    }
}
