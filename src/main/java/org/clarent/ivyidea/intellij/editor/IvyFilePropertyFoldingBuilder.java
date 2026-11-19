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
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.psi.xml.XmlAttributeValue;
import com.intellij.psi.xml.XmlFile;
import com.intellij.psi.xml.XmlText;
import org.apache.ivy.core.settings.IvyVariableContainer;
import org.clarent.ivyidea.intellij.IntellijUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shows the values of the Ivy properties in the ivy file of an IvyIDEA module in place of the references to them,
 * like {@code ${jetty.version}}, as folded regions that expand to the reference.
 */
public class IvyFilePropertyFoldingBuilder extends FoldingBuilderEx implements DumbAware {

    private static final Pattern PROPERTY_REFERENCE = Pattern.compile("\\$\\{([^${}]+)}");

    @Override
    public FoldingDescriptor @NotNull [] buildFoldRegions(@NotNull PsiElement root, @NotNull Document document, boolean quick) {
        if (!(root instanceof XmlFile)) {
            return FoldingDescriptor.EMPTY_ARRAY;
        }
        final Module module = IntellijUtils.findModuleOfIvyFile(((XmlFile) root).getOriginalFile().getVirtualFile(), root.getProject());
        if (module == null) {
            return FoldingDescriptor.EMPTY_ARRAY;
        }
        final IvyVariableContainer variables = IvyFileProperties.getInstance(root.getProject()).getVariables(module);
        if (variables == null) {
            return FoldingDescriptor.EMPTY_ARRAY;
        }
        final boolean collapse = IvyIdeaFoldingSettings.getInstance().isCollapsePropertyReferences();
        final List<FoldingDescriptor> descriptors = new ArrayList<>();
        for (PsiElement element : PsiTreeUtil.findChildrenOfAnyType(root, XmlAttributeValue.class, XmlText.class)) {
            final int offset = element.getTextRange().getStartOffset();
            for (PropertyReference reference : findPropertyReferences(element.getText(), variables::getVariable)) {
                descriptors.add(new FoldingDescriptor(element.getNode(), reference.range.shiftRight(offset), null,
                        reference.value, collapse, Collections.emptySet()));
            }
        }
        return descriptors.toArray(FoldingDescriptor.EMPTY_ARRAY);
    }

    @Nullable
    @Override
    public String getPlaceholderText(@NotNull ASTNode node) {
        return "...";
    }

    @Override
    public boolean isCollapsedByDefault(@NotNull ASTNode node) {
        return IvyIdeaFoldingSettings.getInstance().isCollapsePropertyReferences();
    }

    static final class PropertyReference {
        final TextRange range;
        final String value;

        PropertyReference(TextRange range, String value) {
            this.range = range;
            this.value = value;
        }

        @Override
        public String toString() {
            return range + "=" + value;
        }
    }

    /**
     * Returns the references to properties in the given text that have a value, with their ranges in the text.
     *
     * @param values returns the value of the property with the given name, or {@code null} if it is not defined
     */
    static List<PropertyReference> findPropertyReferences(String text, Function<String, String> values) {
        final List<PropertyReference> references = new ArrayList<>();
        final Matcher matcher = PROPERTY_REFERENCE.matcher(text);
        while (matcher.find()) {
            final String value = values.apply(matcher.group(1));
            if (value != null && !value.isEmpty() && !value.equals(matcher.group())) {
                references.add(new PropertyReference(new TextRange(matcher.start(), matcher.end()), value));
            }
        }
        return references;
    }

    /**
     * Returns whether a fold region with the given text and placeholder is one of this builder.
     */
    static boolean isPropertyReference(String text, @Nullable String placeholder) {
        return placeholder != null && !placeholder.equals(text) && PROPERTY_REFERENCE.matcher(text).matches();
    }
}
