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

package org.clarent.ivyidea.ivy;

import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import org.apache.ivy.Ivy;
import org.apache.ivy.core.module.descriptor.ModuleDescriptor;
import org.apache.ivy.core.module.id.ModuleId;
import org.apache.ivy.core.settings.IvySettings;
import org.clarent.ivyidea.config.IvyIdeaConfigHelper;
import org.clarent.ivyidea.exception.IvySettingsFileReadException;
import org.clarent.ivyidea.exception.IvySettingsNotFoundException;
import org.clarent.ivyidea.intellij.IntellijUtils;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * @author Guy Mahieu
 */

public class IvyManager {

    private final Map<Module, Ivy> configuredIvyInstances = new HashMap<>();
    private final Map<Module, ModuleDescriptor> moduleDescriptors = new HashMap<>();
    private Map<ModuleId, Module> workspaceModules;
    // the Ivy settings URLs that were checked during this resolve
    private final Set<String> checkedSettingsUrls = new HashSet<>();

    private IvyManager() {
    }

    /**
     * Creates the IvyManager for resolving modules of the given project. When dependencies on other modules are
     * detected, this loads the IvyIDEA modules of the project that are not disposed and whose ivy file can be
     * parsed, each with the Ivy settings of the module itself.
     */
    public static IvyManager forProject(Project project) throws IvySettingsNotFoundException, IvySettingsFileReadException {
        final IvyManager ivyManager = new IvyManager();
        if (IvyIdeaConfigHelper.detectDependenciesOnOtherModulesWhileResolving(project)) {
            ivyManager.loadWorkspaceModules(project);
        }
        return ivyManager;
    }

    public synchronized Ivy getIvy(final Module module) throws IvySettingsNotFoundException, IvySettingsFileReadException {
        if (!configuredIvyInstances.containsKey(module)) {
            checkSettingsUrl(module);
            final IvySettings configuredIvySettings = IvyIdeaConfigHelper.createConfiguredIvySettings(module, this);
            final Ivy ivy = IvyUtil.createConfiguredIvyEngine(module, configuredIvySettings);

            configuredIvyInstances.put(module, ivy);
        }
        return configuredIvyInstances.get(module);
    }

    /**
     * Returns the Ivy settings configured so far, for each module that needed them, like the resolved modules and,
     * when dependencies on other modules are detected, the workspace modules.
     */
    public synchronized Map<Module, IvySettings> getConfiguredSettings() {
        final Map<Module, IvySettings> settings = new HashMap<>();
        for (Map.Entry<Module, Ivy> entry : configuredIvyInstances.entrySet()) {
            settings.put(entry.getKey(), entry.getValue().getSettings());
        }
        return settings;
    }

    /**
     * Returns the module descriptor parsed from the ivy file of the given module, or {@code null} if the module has
     * no ivy file, its ivy file can't be parsed, or the module is disposed. The result is cached.
     */
    @Nullable
    public synchronized ModuleDescriptor getModuleDescriptor(Module module) throws IvySettingsNotFoundException, IvySettingsFileReadException {
        if (!moduleDescriptors.containsKey(module)) {
            ModuleDescriptor descriptor = null;
            try {
                final File ivyFile = IvyUtil.getIvyFile(module);
                if (ivyFile != null) {
                    descriptor = IvyUtil.parseIvyFile(ivyFile, getIvy(module));
                }
            } catch (RuntimeException e) {
                // no descriptor
            }
            moduleDescriptors.put(module, descriptor);
        }

        return moduleDescriptors.get(module);
    }

    /**
     * Checks the Ivy settings URL of the given module once per resolve, as checking it reads the whole file, and the
     * modules of a project mostly use the same settings.
     */
    private void checkSettingsUrl(Module module) throws IvySettingsNotFoundException, IvySettingsFileReadException {
        final String settingsFile = IvyIdeaConfigHelper.getIvySettingsFile(module);
        if (IvyIdeaConfigHelper.isSettingsUrl(settingsFile) && !checkedSettingsUrls.contains(settingsFile)) {
            IvyIdeaConfigHelper.checkSettingsUrl(module, settingsFile);
            checkedSettingsUrls.add(settingsFile);
        }
    }

    private void loadWorkspaceModules(Project project) throws IvySettingsNotFoundException, IvySettingsFileReadException {
        final Map<ModuleId, Module> modules = new HashMap<>();
        for (Module module : IntellijUtils.getAllModulesWithIvyIdeaFacet(project)) {
            if (module.isDisposed()) {
                continue;
            }
            final ModuleDescriptor descriptor = getModuleDescriptor(module);
            if (descriptor != null) {
                modules.put(descriptor.getModuleRevisionId().getModuleId(), module);
            }
        }
        workspaceModules = modules;
    }

    /**
     * Returns the workspace modules: the IvyIDEA modules of the project whose ivy file could be parsed, if
     * dependencies on other modules are detected.
     */
    public Collection<Module> getWorkspaceModules() {
        return workspaceModules == null ? Collections.emptySet() : new HashSet<>(workspaceModules.values());
    }

    /**
     * Returns the workspace module with the given organisation and name, or {@code null} if there is none. If
     * dependencies on other modules are not detected, or while the workspace modules are being loaded, this always
     * returns {@code null}.
     *
     * @see #forProject(Project)
     */
    @Nullable
    public Module getWorkspaceModule(ModuleId moduleId) {
        return workspaceModules == null ? null : workspaceModules.get(moduleId);
    }

    /**
     * Returns the module descriptor of the workspace module with the given organisation and name.
     *
     * @see #getWorkspaceModule(ModuleId)
     */
    @Nullable
    public ModuleDescriptor getWorkspaceModuleDescriptor(ModuleId moduleId) {
        final Module module = getWorkspaceModule(moduleId);
        return module == null ? null : moduleDescriptors.get(module);
    }
}
