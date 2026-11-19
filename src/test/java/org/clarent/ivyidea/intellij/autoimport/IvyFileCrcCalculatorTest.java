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

package org.clarent.ivyidea.intellij.autoimport;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.clarent.ivyidea.intellij.autoimport.IvyFileCrcCalculator.calculateCrc;

public class IvyFileCrcCalculatorTest {

    private static final String IVY_FILE = String.join("\n",
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>",
            "<ivy-module version=\"2.0\">",
            "  <info organisation=\"com.luciad\" module=\"client\" status=\"integration\">",
            "    <license name=\"Apache\" url=\"https://www.apache.org/licenses/LICENSE-2.0\"/>",
            "    <ivyauthor name=\"Someone\"/>",
            "    <description>Used by the <b>server</b>.</description>",
            "  </info>",
            "  <configurations>",
            "    <conf name=\"default\" description=\"The runtime classpath\"/>",
            "    <conf name=\"test\" extends=\"default\"/>",
            "  </configurations>",
            "  <dependencies>",
            "    <dependency org=\"org.slf4j\" name=\"slf4j-api\" rev=\"2.0.19\" conf=\"default\"/>",
            "  </dependencies>",
            "</ivy-module>");

    private static boolean sameCrc(String changed) {
        return calculateCrc(IVY_FILE) == calculateCrc(changed);
    }

    @Test
    public void ignoresDescriptionElement() {
        assertThat(sameCrc(IVY_FILE.replace("Used by the <b>server</b>.", "Used by the client."))).isTrue();
        assertThat(sameCrc(IVY_FILE.replace("<description>Used by the <b>server</b>.</description>", "<description/>"))).isTrue();
        assertThat(sameCrc(IVY_FILE.replace("    <description>Used by the <b>server</b>.</description>\n", ""))).isTrue();
    }

    @Test
    public void ignoresAuthorAndLicense() {
        assertThat(sameCrc(IVY_FILE.replace("Someone", "Someone else"))).isTrue();
        assertThat(sameCrc(IVY_FILE.replace("name=\"Apache\"", "name=\"Apache 2\""))).isTrue();
    }

    @Test
    public void ignoresDescriptionAttribute() {
        assertThat(sameCrc(IVY_FILE.replace("The runtime classpath", "Everything at runtime"))).isTrue();
        assertThat(sameCrc(IVY_FILE.replace(" description=\"The runtime classpath\"", ""))).isTrue();
        assertThat(sameCrc(IVY_FILE.replace("<conf name=\"test\" extends=\"default\"/>",
                "<conf name=\"test\" extends=\"default\" description=\"For the tests\"/>"))).isTrue();
    }

    @Test
    public void ignoresCommentsAndWhitespace() {
        assertThat(sameCrc(IVY_FILE.replace("  <dependencies>", "  <!-- the dependencies -->\n\n    <dependencies>"))).isTrue();
    }

    @Test
    public void seesChangesThatMatter() {
        assertThat(sameCrc(IVY_FILE.replace("2.0.19", "2.0.20"))).isFalse();
        assertThat(sameCrc(IVY_FILE.replace("extends=\"default\"", "extends=\"core\""))).isFalse();
        assertThat(sameCrc(IVY_FILE.replace("status=\"integration\"", "status=\"release\""))).isFalse();
        // a dependency on a module named like an ignored element
        assertThat(sameCrc(IVY_FILE.replace("name=\"slf4j-api\"", "name=\"description\""))).isFalse();
    }

    @Test
    public void seesChangesAfterIgnoredParts() {
        // the parts after an ignored element or attribute still count
        assertThat(sameCrc(IVY_FILE.replace("org=\"org.slf4j\"", "org=\"org.slf4j.new\""))).isFalse();
        assertThat(sameCrc(IVY_FILE.replace("<conf name=\"test\"", "<conf name=\"tests\""))).isFalse();
    }
}
