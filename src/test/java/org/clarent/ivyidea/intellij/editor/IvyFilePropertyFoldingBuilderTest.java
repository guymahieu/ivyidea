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

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.clarent.ivyidea.intellij.editor.IvyFilePropertyFoldingBuilder.findPropertyReferences;
import static org.clarent.ivyidea.intellij.editor.IvyFilePropertyFoldingBuilder.isPropertyReference;

public class IvyFilePropertyFoldingBuilderTest {

    private final Map<String, String> values = new HashMap<>();

    @Test
    public void findsReferenceWithItsRange() {
        values.put("jetty.version", "12.0.16");
        assertThat(findPropertyReferences("\"${jetty.version}\"", values::get))
                .hasToString("[(1,17)=12.0.16]");
    }

    @Test
    public void findsSeveralReferencesInOneValue() {
        values.put("major", "2027");
        values.put("minor", "0");
        assertThat(findPropertyReferences("rev=\"${major}.${minor}\"", values::get))
                .hasToString("[(5,13)=2027, (14,22)=0]");
    }

    @Test
    public void skipsUndefinedAndEmptyProperties() {
        values.put("empty", "");
        assertThat(findPropertyReferences("${undefined} ${empty}", values::get)).isEmpty();
    }

    @Test
    public void skipsPropertyThatIsItsOwnReference() {
        // what Ivy returns for a property that refers to itself
        values.put("self", "${self}");
        assertThat(findPropertyReferences("${self}", values::get)).isEmpty();
    }

    @Test
    public void ignoresTextWithoutReferences() {
        values.put("name", "value");
        assertThat(findPropertyReferences("$name {name} ${} $${", values::get)).isEmpty();
    }

    @Test
    public void recognizesItsFoldRegions() {
        assertThat(isPropertyReference("${jetty.version}", "12.0.16")).isTrue();
        assertThat(isPropertyReference("${jetty.version}", null)).isFalse();
        assertThat(isPropertyReference("<dependency>...</dependency>", "...")).isFalse();
    }
}
