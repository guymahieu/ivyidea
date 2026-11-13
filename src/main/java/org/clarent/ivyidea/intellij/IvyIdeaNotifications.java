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

package org.clarent.ivyidea.intellij;

import com.intellij.notification.Notification;
import com.intellij.notification.NotificationAction;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import org.clarent.ivyidea.resolve.ResolveSummary;

/**
 * The balloon notifications of IvyIDEA. Users can change how they are shown in Settings | Appearance &amp; Behavior |
 * Notifications, under the IvyIDEA group.
 */
public final class IvyIdeaNotifications {

    /** The id of the notification group registered in plugin.xml. */
    public static final String GROUP_ID = "IvyIDEA";

    private IvyIdeaNotifications() {
    }

    /**
     * Shows that a resolve succeeded.
     *
     * @param notifySuccess false to show nothing when the resolve found no problems, for resolves the user didn't
     *                      start, like the automatic resolve after a change
     */
    public static void resolveFinished(Project project, ResolveSummary summary, boolean notifySuccess) {
        if (project.isDisposed() || (!summary.hasProblems() && !notifySuccess)) {
            return;
        }
        Notification notification = NotificationGroupManager.getInstance().getNotificationGroup(GROUP_ID)
                .createNotification(summary.getTitle(), summary.getContent(),
                        summary.hasProblems() ? NotificationType.WARNING : NotificationType.INFORMATION);
        if (summary.hasProblems()) {
            notification.addAction(NotificationAction.createSimple("Show console", () -> {
                ToolWindow toolWindow = IntellijUtils.getToolWindow(project);
                if (toolWindow != null) {
                    toolWindow.activate(null);
                }
            }));
        }
        notification.notify(project);
    }
}
