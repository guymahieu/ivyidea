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

import java.util.List;
import java.util.Locale;

/**
 * What a finished resolve did, for the notification shown when it is done.
 */
public final class ResolveSummary {

    private final int moduleCount;
    private final int problemCount;
    private final int modulesWithProblems;
    private final long durationMillis;

    public ResolveSummary(int moduleCount, int problemCount, int modulesWithProblems, long durationMillis) {
        this.moduleCount = moduleCount;
        this.problemCount = problemCount;
        this.modulesWithProblems = modulesWithProblems;
        this.durationMillis = durationMillis;
    }

    static ResolveSummary of(List<IntellijDependencyResolver> resolvers, long durationMillis) {
        int problemCount = 0;
        int modulesWithProblems = 0;
        for (IntellijDependencyResolver resolver : resolvers) {
            int problems = resolver.getProblems().size();
            problemCount += problems;
            if (problems > 0) {
                modulesWithProblems++;
            }
        }
        return new ResolveSummary(resolvers.size(), problemCount, modulesWithProblems, durationMillis);
    }

    public boolean hasProblems() {
        return problemCount > 0;
    }

    public String getTitle() {
        return hasProblems() ? "IvyIDEA resolve finished with problems" : "IvyIDEA resolve finished";
    }

    public String getContent() {
        if (moduleCount == 0) {
            return "No IvyIDEA modules to resolve";
        }
        String resolved = "Resolved " + count(moduleCount, "module") + " in " + formatDuration(durationMillis);
        if (!hasProblems()) {
            return resolved;
        }
        String problems = count(problemCount, "problem");
        if (moduleCount > 1) {
            problems += " in " + count(modulesWithProblems, "module");
        }
        return resolved + ", " + problems;
    }

    static String formatDuration(long millis) {
        if (millis < 60_000) {
            return String.format(Locale.ROOT, "%.1f s", millis / 1000.0);
        }
        long seconds = Math.round(millis / 1000.0);
        return (seconds / 60) + " min " + (seconds % 60) + " s";
    }

    private static String count(int count, String noun) {
        return count + " " + noun + (count == 1 ? "" : "s");
    }
}
