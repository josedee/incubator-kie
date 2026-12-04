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
package org.kie.kogito.process.migration;

import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.kie.kogito.Application;
import org.kie.kogito.Model;
import org.kie.kogito.process.Process;
import org.kie.kogito.process.ProcessInstanceReadMode;
import org.kie.kogito.process.Processes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public abstract class BaseProcessInstanceMigrationResource<T> implements ProcessInstanceMigration<T> {

    Logger logger = LoggerFactory.getLogger(BaseProcessInstanceMigrationResource.class);

    private Supplier<Processes> processes;

    private Application application;

    public BaseProcessInstanceMigrationResource(Processes processes, Application application) {
        this(() -> processes, application);
    }

    public BaseProcessInstanceMigrationResource(Supplier<Processes> processes, Application application) {
        this.processes = processes;
        this.application = application;
    }

    public T doMigrateInstance(String processId, ProcessMigrationSpec migrationSpec, String processInstanceId) {
        try {
            Process<? extends Model> process = resolveOwner(processId, processInstanceId);
            process.instances().migrateProcessInstances(migrationSpec.getTargetProcessId(), migrationSpec.getTargetProcessVersion(), processInstanceId);
            Map<String, Object> message = new HashMap<>();
            message.put("message", processInstanceId + " instance migrated");
            message.put("processInstanceId", processInstanceId);
            return buildOkResponse(message);
        } catch (Exception e) {
            logger.error("An exception occurred during migration of a process instance. ", e);
            return badRequestResponse("An exception occurred during migration of a process instance. Please check the logs for more information.");
        }
    }

    public T doMigrateAllInstances(String processId, ProcessMigrationSpec migrationSpec) {
        try {
            long numberOfProcessInstanceMigrated = 0;
            for (Process<? extends Model> source : migrationSources(processId, migrationSpec)) {
                numberOfProcessInstanceMigrated += source.instances().migrateAll(migrationSpec.getTargetProcessId(), migrationSpec.getTargetProcessVersion());
            }
            Map<String, Object> message = new HashMap<>();
            message.put("message", "All instances migrated");
            message.put("numberOfProcessInstanceMigrated", numberOfProcessInstanceMigrated);
            return buildOkResponse(message);
        } catch (Exception e) {
            logger.error("An exception occurred during migration of process instances. ", e);
            return badRequestResponse("An exception occurred during migration of process instances. Please check the logs for more information.");
        }
    }

    /**
     * The request carries only the process id. An instance stays bound to the version that created it, so when several versions
     * share the id, the source is the version that owns the instance. Falls back to the default definition otherwise.
     */
    private Process<? extends Model> resolveOwner(String processId, String processInstanceId) {
        Process<? extends Model> defaultDefinition = processes.get().processById(processId);
        List<Process<? extends Model>> versions = versionsOf(processId);
        if (versions.size() <= 1) {
            return defaultDefinition;
        }
        return versions.stream()
                .filter(candidate -> candidate.instances().findById(processInstanceId, ProcessInstanceReadMode.READ_ONLY).isPresent())
                .findFirst()
                .orElse(defaultDefinition);
    }

    /**
     * When several versions share the id, every version except the target is a source. With a single definition the behaviour is
     * unchanged.
     */
    private List<Process<? extends Model>> migrationSources(String processId, ProcessMigrationSpec migrationSpec) {
        List<Process<? extends Model>> versions = versionsOf(processId);
        if (versions.size() <= 1) {
            return List.of(processes.get().processById(processId));
        }
        return versions.stream()
                .filter(candidate -> !(Objects.equals(candidate.id(), migrationSpec.getTargetProcessId())
                        && Objects.equals(candidate.version(), migrationSpec.getTargetProcessVersion())))
                .toList();
    }

    private List<Process<? extends Model>> versionsOf(String processId) {
        return processes.get().processes().stream()
                .filter(candidate -> processId.equals(candidate.id()))
                .collect(Collectors.toList());
    }

    protected abstract <R> T buildOkResponse(R body);

    protected abstract T badRequestResponse(String message);

    protected abstract T notFoundResponse(String message);

}
