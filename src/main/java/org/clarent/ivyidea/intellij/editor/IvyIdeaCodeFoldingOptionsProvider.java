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

import com.intellij.application.options.editor.CodeFoldingOptionsProvider;
import com.intellij.openapi.options.BeanConfigurable;

/**
 * The IvyIDEA section in the "Fold by default" list of Settings | Editor | General | Code Folding.
 */
public class IvyIdeaCodeFoldingOptionsProvider extends BeanConfigurable<IvyIdeaFoldingSettings> implements CodeFoldingOptionsProvider {

    public IvyIdeaCodeFoldingOptionsProvider() {
        super(IvyIdeaFoldingSettings.getInstance(), "IvyIDEA");
        final IvyIdeaFoldingSettings settings = getInstance();
        checkBox("Property references", settings::isCollapsePropertyReferences, settings::setCollapsePropertyReferences);
        checkBox("Module info", settings::isCollapseInfo, settings::setCollapseInfo);
        checkBox("Configurations", settings::isCollapseConfigurations, settings::setCollapseConfigurations);
        checkBox("Publications", settings::isCollapsePublications, settings::setCollapsePublications);
    }
}
