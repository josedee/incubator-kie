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
package org.kie.kogito.app.jobs.integrations;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.kie.kogito.Model;
import org.kie.kogito.app.jobs.impl.JobDetailsHelper;
import org.kie.kogito.jobs.ExactExpirationTime;
import org.kie.kogito.jobs.descriptors.ProcessJobDescription;
import org.kie.kogito.jobs.service.model.JobDetails;
import org.kie.kogito.process.Process;
import org.kie.kogito.process.ProcessInstance;
import org.kie.kogito.process.Processes;
import org.kie.kogito.services.uow.CollectingUnitOfWorkFactory;
import org.kie.kogito.services.uow.DefaultUnitOfWorkManager;

import static org.assertj.core.api.Assertions.assertThat;

class ProcessJobExecutorTest {

    private static final String PROCESS_ID = "timerProcess";

    /**
     * Process definitions that record the instances started on them, keyed by version.
     */
    private static class Definitions implements Processes {

        final Map<String, Process<? extends Model>> byVersion = new LinkedHashMap<>();
        final List<String> startedVersions = new ArrayList<>();
        final String defaultVersion;

        Definitions(String defaultVersion, String... versions) {
            this.defaultVersion = defaultVersion;
            for (String version : versions) {
                byVersion.put(version, definition(version));
            }
        }

        @SuppressWarnings("unchecked")
        private Process<? extends Model> definition(String version) {
            ProcessInstance<?> instance = (ProcessInstance<?>) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { ProcessInstance.class },
                    (proxy, method, args) -> {
                        if (method.getName().equals("start")) {
                            startedVersions.add(version);
                        }
                        return null;
                    });
            return (Process<? extends Model>) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Process.class },
                    (proxy, method, args) -> switch (method.getName()) {
                    case "id" -> PROCESS_ID;
                    case "version" -> version;
                    case "createInstance" -> instance;
                    case "hashCode" -> version.hashCode();
                    case "equals" -> proxy == args[0];
                    default -> null;
                    });
        }

        @Override
        public Process<? extends Model> processById(String processId) {
            return PROCESS_ID.equals(processId) ? byVersion.get(defaultVersion) : null;
        }

        @Override
        public Process<? extends Model> processById(String processId, String version) {
            if (version == null) {
                return processById(processId);
            }
            return PROCESS_ID.equals(processId) ? byVersion.get(version) : null;
        }

        @Override
        public Collection<String> processIds() {
            return List.of(PROCESS_ID);
        }

        @Override
        public Collection<Process<? extends Model>> processes() {
            return List.copyOf(byVersion.values());
        }
    }

    private static void fire(Definitions definitions, String processVersion) {
        ProcessJobExecutor executor = new ProcessJobExecutor(definitions, new DefaultUnitOfWorkManager(new CollectingUnitOfWorkFactory()));
        ProcessJobDescription description = ProcessJobDescription.of(ExactExpirationTime.of(ZonedDateTime.now().plus(Duration.ofMinutes(1))), PROCESS_ID, processVersion);
        JobDetails details = JobDetailsHelper.newScheduledJobDetails(description);
        executor.execute(details);
    }

    @Test
    void timerStartsTheVersionThatDeclaredIt() {
        Definitions definitions = new Definitions("2.0.0", "1.0.0", "2.0.0");

        fire(definitions, "1.0.0");

        assertThat(definitions.startedVersions).containsExactly("1.0.0");
    }

    @Test
    void timerOfTheDefaultVersionStartsTheDefaultVersion() {
        Definitions definitions = new Definitions("2.0.0", "1.0.0", "2.0.0");

        fire(definitions, "2.0.0");

        assertThat(definitions.startedVersions).containsExactly("2.0.0");
    }

    @Test
    void timerFallsBackToTheDefaultWhenItsVersionIsNoLongerDeployed() {
        Definitions definitions = new Definitions("2.0.0", "2.0.0");

        fire(definitions, "1.0.0");

        assertThat(definitions.startedVersions).containsExactly("2.0.0");
    }

    @Test
    void timerWithoutVersionStartsTheDefault() {
        Definitions definitions = new Definitions("2.0.0", "1.0.0", "2.0.0");

        fire(definitions, null);

        assertThat(definitions.startedVersions).containsExactly("2.0.0");
    }
}
