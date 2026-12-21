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

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.util.xmlb.XmlSerializerUtil;
import org.jetbrains.annotations.NotNull;

/**
 * The IvyIDEA options of Settings | Editor | General | Code Folding. They apply to the whole IDE, like the other
 * options on that page.
 */
@Service(Service.Level.APP)
@State(name = "IvyIdeaFoldingSettings", storages = @Storage("editor.xml"))
public final class IvyIdeaFoldingSettings implements PersistentStateComponent<IvyIdeaFoldingSettings> {

    private boolean collapsePropertyReferences = true;
    private boolean collapseInfo = true;
    private boolean collapseConfigurations = true;
    private boolean collapsePublications = true;

    public static IvyIdeaFoldingSettings getInstance() {
        return ApplicationManager.getApplication().getService(IvyIdeaFoldingSettings.class);
    }

    /**
     * Whether the references to Ivy properties in the ivy files are folded to their values when a file is opened.
     */
    public boolean isCollapsePropertyReferences() {
        return collapsePropertyReferences;
    }

    public void setCollapsePropertyReferences(boolean collapsePropertyReferences) {
        this.collapsePropertyReferences = collapsePropertyReferences;
    }

    /**
     * Whether the content of the {@code <info>} element of the ivy files is folded when a file is opened.
     */
    public boolean isCollapseInfo() {
        return collapseInfo;
    }

    public void setCollapseInfo(boolean collapseInfo) {
        this.collapseInfo = collapseInfo;
    }

    /**
     * Whether the content of the {@code <configurations>} element of the ivy files is folded when a file is opened.
     */
    public boolean isCollapseConfigurations() {
        return collapseConfigurations;
    }

    public void setCollapseConfigurations(boolean collapseConfigurations) {
        this.collapseConfigurations = collapseConfigurations;
    }

    /**
     * Whether the content of the {@code <publications>} element of the ivy files is folded when a file is opened.
     */
    public boolean isCollapsePublications() {
        return collapsePublications;
    }

    public void setCollapsePublications(boolean collapsePublications) {
        this.collapsePublications = collapsePublications;
    }

    @Override
    public IvyIdeaFoldingSettings getState() {
        return this;
    }

    @Override
    public void loadState(@NotNull IvyIdeaFoldingSettings state) {
        XmlSerializerUtil.copyBean(state, this);
    }
}
