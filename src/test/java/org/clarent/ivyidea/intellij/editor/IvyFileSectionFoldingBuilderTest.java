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

import com.intellij.lang.folding.FoldingDescriptor;
import com.intellij.openapi.editor.Document;
import com.intellij.psi.xml.XmlFile;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class IvyFileSectionFoldingBuilderTest extends BasePlatformTestCase {

    private static final String IVY_FILE = String.join("\n",
            "<ivy-module version=\"2.0\" xmlns:l=\"http://www.luciad.com/ivy\">",
            "  <info organisation=\"com.luciad\" module=\"client\" status=\"integration\">",
            "    <description>The client.</description>",
            "    <l:prerequisites>",
            "      <l:dependency org=\"com.google.guava\" name=\"guava\"/>",
            "    </l:prerequisites>",
            "  </info>",
            "  <configurations defaultconfmapping=\"default->@\">",
            "    <conf name=\"default\"/>",
            "    <conf name=\"test\" extends=\"default\"/>",
            "  </configurations>",
            "  <publications>",
            "    <artifact name=\"client\" type=\"jar\"/>",
            "    <artifact name=\"client-sources\" type=\"source\" ext=\"jar\"/>",
            "  </publications>",
            "  <dependencies>",
            "    <dependency org=\"org.slf4j\" name=\"slf4j-api\" rev=\"2.0.19\"/>",
            "  </dependencies>",
            "</ivy-module>");

    private List<String> foldRegions(String text, boolean collapseInfo, boolean collapseConfigurations,
                                     boolean collapsePublications) {
        final XmlFile file = (XmlFile) myFixture.configureByText("ivy.xml", text);
        final Document document = myFixture.getEditor().getDocument();
        final List<String> regions = new ArrayList<>();
        for (FoldingDescriptor descriptor : IvyFileSectionFoldingBuilder.buildFoldRegions(file, document, collapseInfo, collapseConfigurations,
                collapsePublications)) {
            final String folded = document.getText(descriptor.getRange());
            regions.add(descriptor.getPlaceholderText() + (descriptor.isCollapsedByDefault() ? " (collapsed)" : "")
                    + " starts with " + folded.trim().substring(0, folded.trim().indexOf('>') + 1));
        }
        return regions;
    }

    public void testFoldsContentOfTheSections() {
        assertThat(foldRegions(IVY_FILE, true, true, true)).containsExactly(
                "... (collapsed) starts with <description>",
                "2 configurations (collapsed) starts with <conf name=\"default\"/>",
                "2 artifacts (collapsed) starts with <artifact name=\"client\" type=\"jar\"/>");
    }

    public void testKeepsStartTagsVisible() {
        final XmlFile file = (XmlFile) myFixture.configureByText("ivy.xml", IVY_FILE);
        final Document document = myFixture.getEditor().getDocument();
        for (FoldingDescriptor descriptor : IvyFileSectionFoldingBuilder.buildFoldRegions(file, document, true, true, true)) {
            final String folded = document.getText(descriptor.getRange());
            assertThat(folded).doesNotContain("organisation=").doesNotContain("defaultconfmapping=");
            assertThat(folded).doesNotContain("</info>").doesNotContain("</configurations>").doesNotContain("</publications>");
        }
    }

    public void testFollowsTheSettings() {
        assertThat(foldRegions(IVY_FILE, false, true, false)).containsExactly(
                "... starts with <description>",
                "2 configurations (collapsed) starts with <conf name=\"default\"/>",
                "2 artifacts starts with <artifact name=\"client\" type=\"jar\"/>");
    }

    public void testSkipsSectionsOnOneLineOrWithoutElements() {
        assertThat(foldRegions(String.join("\n",
                "<ivy-module version=\"2.0\">",
                "  <info organisation=\"com.luciad\" module=\"client\"><description>The client.</description></info>",
                "  <configurations>",
                "  </configurations>",
                "  <publications/>",
                "</ivy-module>"), true, true, true)).isEmpty();
    }

    public void testFoldsSectionWithOnlyAComment() {
        assertThat(foldRegions(String.join("\n",
                "<ivy-module version=\"2.0\">",
                "  <publications>",
                "    <!--Artifacts are filled in by build script-->",
                "  </publications>",
                "</ivy-module>"), true, true, true)).containsExactly(
                "... (collapsed) starts with <!--Artifacts are filled in by build script-->");
    }

    public void testShowsDotsWithoutConfigurationsOrArtifacts() {
        assertThat(foldRegions(String.join("\n",
                "<ivy-module version=\"2.0\">",
                "  <configurations>",
                "    <include file=\"configurations.xml\"/>",
                "  </configurations>",
                "</ivy-module>"), true, true, true)).containsExactly(
                "... (collapsed) starts with <include file=\"configurations.xml\"/>");
    }

    public void testCountsOneConfiguration() {
        assertThat(foldRegions(String.join("\n",
                "<ivy-module version=\"2.0\">",
                "  <configurations>",
                "    <conf name=\"default\"/>",
                "  </configurations>",
                "</ivy-module>"), true, true, true)).containsExactly("1 configuration (collapsed) starts with <conf name=\"default\"/>");
    }
}
