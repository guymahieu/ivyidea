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

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class ResolveSummaryTest {

    @Test
    public void withoutProblems() {
        ResolveSummary summary = new ResolveSummary(14, 0, 0, 6_240);
        assertThat(summary.hasProblems()).isFalse();
        assertThat(summary.getTitle()).isEqualTo("IvyIDEA resolve finished");
        assertThat(summary.getContent()).isEqualTo("Resolved 14 modules in 6.2 s");
    }

    @Test
    public void withProblems() {
        ResolveSummary summary = new ResolveSummary(14, 3, 2, 6_240);
        assertThat(summary.hasProblems()).isTrue();
        assertThat(summary.getTitle()).isEqualTo("IvyIDEA resolve finished with problems");
        assertThat(summary.getContent()).isEqualTo("Resolved 14 modules in 6.2 s, 3 problems in 2 modules");
    }

    @Test
    public void singleModule() {
        assertThat(new ResolveSummary(1, 1, 1, 800).getContent()).isEqualTo("Resolved 1 module in 0.8 s, 1 problem");
    }

    @Test
    public void noModules() {
        assertThat(new ResolveSummary(0, 0, 0, 10).getContent()).isEqualTo("No IvyIDEA modules to resolve");
    }

    @Test
    public void formatDuration() {
        assertThat(ResolveSummary.formatDuration(59_940)).isEqualTo("59.9 s");
        assertThat(ResolveSummary.formatDuration(125_400)).isEqualTo("2 min 5 s");
    }
}
