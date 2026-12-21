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

import com.intellij.lang.ASTNode;
import com.intellij.lang.folding.FoldingBuilderEx;
import com.intellij.lang.folding.FoldingDescriptor;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.xml.XmlFile;
import com.intellij.psi.xml.XmlTag;
import org.clarent.ivyidea.intellij.IntellijUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Folds the content of the {@code <info>}, {@code <configurations>} and {@code <publications>} elements of the ivy file
 * of an IvyIDEA module, which are mostly the same in every module, so the dependencies come first. The start tags stay
 * visible, with the organisation, name and status of the module.
 */
public class IvyFileSectionFoldingBuilder extends FoldingBuilderEx implements DumbAware {

    private static final String INFO = "info";
    private static final String CONFIGURATIONS = "configurations";
    private static final String PUBLICATIONS = "publications";

    @Override
    public FoldingDescriptor @NotNull [] buildFoldRegions(@NotNull PsiElement root, @NotNull Document document, boolean quick) {
        if (!(root instanceof XmlFile)
                || IntellijUtils.findModuleOfIvyFile(((XmlFile) root).getOriginalFile().getVirtualFile(), root.getProject()) == null) {
            return FoldingDescriptor.EMPTY_ARRAY;
        }
        final IvyIdeaFoldingSettings settings = IvyIdeaFoldingSettings.getInstance();
        return buildFoldRegions((XmlFile) root, document, settings.isCollapseInfo(), settings.isCollapseConfigurations(),
                settings.isCollapsePublications())
                .toArray(FoldingDescriptor.EMPTY_ARRAY);
    }

    static List<FoldingDescriptor> buildFoldRegions(XmlFile file, Document document, boolean collapseInfo,
                                                    boolean collapseConfigurations, boolean collapsePublications) {
        final XmlTag module = file.getRootTag();
        if (module == null) {
            return Collections.emptyList();
        }
        final List<FoldingDescriptor> descriptors = new ArrayList<>();
        addContent(descriptors, module.findFirstSubTag(INFO), document, collapseInfo);
        addContent(descriptors, module.findFirstSubTag(CONFIGURATIONS), document, collapseConfigurations);
        addContent(descriptors, module.findFirstSubTag(PUBLICATIONS), document, collapsePublications);
        return descriptors;
    }

    /**
     * Adds a region for the content of the given tag, if it spans several lines.
     */
    private static void addContent(List<FoldingDescriptor> descriptors, @Nullable XmlTag tag, Document document, boolean collapse) {
        if (tag == null || tag.getValue().getChildren().length == 0) {
            return;
        }
        final TextRange range = tag.getValue().getTextRange();
        final String placeholder = getPlaceholder(tag);
        if (range.isEmpty() || placeholder == null
                || document.getLineNumber(range.getStartOffset()) == document.getLineNumber(range.getEndOffset())) {
            return;
        }
        descriptors.add(new FoldingDescriptor(tag.getNode(), range, null, placeholder, collapse, Collections.emptySet()));
    }

    /**
     * Returns the text shown for the folded content of the given tag: the number of configurations or artifacts, and
     * "..." for the module info or content without them, like a comment. Returns {@code null} for content that is
     * only whitespace.
     */
    @Nullable
    static String getPlaceholder(XmlTag tag) {
        if (tag.getValue().getText().isBlank()) {
            return null;
        }
        final int count;
        final String noun;
        if (CONFIGURATIONS.equals(tag.getName())) {
            count = tag.findSubTags("conf").length;
            noun = "configuration";
        } else if (PUBLICATIONS.equals(tag.getName())) {
            count = tag.findSubTags("artifact").length;
            noun = "artifact";
        } else {
            return "...";
        }
        return count == 0 ? "..." : count + " " + noun + (count == 1 ? "" : "s");
    }

    @Nullable
    @Override
    public String getPlaceholderText(@NotNull ASTNode node) {
        return "...";
    }

    @Override
    public boolean isCollapsedByDefault(@NotNull ASTNode node) {
        final IvyIdeaFoldingSettings settings = IvyIdeaFoldingSettings.getInstance();
        final PsiElement element = node.getPsi();
        final String name = element instanceof XmlTag ? ((XmlTag) element).getName() : "";
        switch (name) {
            case INFO:
                return settings.isCollapseInfo();
            case PUBLICATIONS:
                return settings.isCollapsePublications();
            default:
                return settings.isCollapseConfigurations();
        }
    }
}
