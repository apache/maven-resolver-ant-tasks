/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.resolver.internal.ant;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.apache.maven.resolver.internal.ant.types.Mirror;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.Task;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.repository.RemoteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MirrorSelectorTest {

    @TempDir
    File folder;

    @Test
    void blockedMirrorFromSettingsBlocksTheRepository() throws Exception {
        assertEquals(true, mirrorOfCentral("<blocked>true</blocked>").isBlocked());
    }

    @Test
    void mirrorFromSettingsIsNotBlockedByDefault() throws Exception {
        assertEquals(false, mirrorOfCentral("").isBlocked());
    }

    @Test
    void externalHttpRepositoryIsBlocked() throws Exception {
        RemoteRepository mirror = mirrorOf("http://repo.example.com/", "", null);
        assertEquals("maven-default-http-blocker", mirror.getId());
        assertEquals(true, mirror.isBlocked());
    }

    @Test
    void localHttpAndHttpsRepositoriesAreNotBlocked() throws Exception {
        assertNull(mirrorOf("http://localhost:8081/", "", null));
        assertNull(mirrorOf("http://127.0.0.1:8081/", "", null));
        assertNull(mirrorOf("https://repo.example.com/", "", null));
    }

    @Test
    void mirrorInTheBuildAllowsAnHttpRepository() throws Exception {
        Mirror allowed = new Mirror();
        allowed.setId("allowed");
        allowed.setUrl("http://repo.example.com/");
        allowed.setMirrorOf("central");

        RemoteRepository mirror = mirrorOf("http://repo.example.com/", "", allowed);
        assertEquals("allowed", mirror.getId());
        assertEquals(false, mirror.isBlocked());
    }

    @Test
    void settingsReplaceTheHttpBlocker() throws Exception {
        String replaced = "<mirror><id>maven-default-http-blocker</id><mirrorOf>none</mirrorOf>"
                + "<url>http://0.0.0.0/</url></mirror>";
        assertNull(mirrorOf("http://repo.example.com/", replaced, null));
    }

    private RemoteRepository mirrorOfCentral(String blocked) throws Exception {
        RemoteRepository mirror = mirrorOf(
                "https://repo.maven.apache.org/maven2/",
                "<mirror><id>test-mirror</id><mirrorOf>central</mirrorOf><url>https://mirror.example.com/</url>"
                        + blocked + "</mirror>",
                null);
        assertEquals("test-mirror", mirror.getId());
        return mirror;
    }

    private RemoteRepository mirrorOf(String url, String settingsMirrors, Mirror antMirror) throws Exception {
        File settings = new File(folder, "settings.xml");
        String content = "<settings><mirrors>" + settingsMirrors + "</mirrors></settings>";
        Files.write(settings.toPath(), content.getBytes(StandardCharsets.UTF_8));

        Project project = new Project();
        project.setProperty("user.home", System.getProperty("user.home"));
        project.setProperty("maven.repo.local", new File(folder, "repo").getAbsolutePath());
        Task task = new Task() {};
        task.setProject(project);
        AntRepoSys repoSys = AntRepoSys.getInstance(project);
        repoSys.setUserSettings(settings);
        if (antMirror != null) {
            repoSys.addMirror(antMirror);
        }

        try (RepositorySystemSession.CloseableSession session = repoSys.getSession(task, null)) {
            RemoteRepository central = new RemoteRepository.Builder("central", "default", url).build();
            return session.getMirrorSelector().getMirror(central);
        }
    }
}
