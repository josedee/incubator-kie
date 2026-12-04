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
package org.kie.kogito.process;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.kie.kogito.KogitoEngine;
import org.kie.kogito.Model;

public interface Processes extends KogitoEngine {

    default Optional<Process<? extends Model>> processByProcessInstanceId(String processInstanceId) {
        // every registered definition is searched, not only the default version of each id, because an
        // instance stays bound to the version that created it. Definitions that are created lazily are
        // not part of processes() yet, so the default definition of each id is searched as well.
        for (Process<? extends Model> process : processes()) {
            if (process.instances().findById(processInstanceId, ProcessInstanceReadMode.READ_ONLY).isPresent()) {
                return Optional.of(process);
            }
        }
        for (String processId : processIds()) {
            Process<? extends Model> process = processById(processId);
            if (process != null && process.instances().findById(processInstanceId, ProcessInstanceReadMode.READ_ONLY).isPresent()) {
                return Optional.of(process);
            }
        }
        return Optional.empty();
    }

    /**
     * Resolves a process definition without specifying a version. When several versions of the process are
     * registered, the default one is returned.
     */
    Process<? extends Model> processById(String processId);

    /**
     * Resolves a process definition by id and version.
     *
     * @param processId the process id
     * @param version the process version. When {@code null}, this is equivalent to {@link #processById(String)}.
     * @return the definition, or {@code null} if there is none for that id and version
     */
    default Process<? extends Model> processById(String processId, String version) {
        Process<? extends Model> process = processById(processId);
        if (process == null || version == null || Objects.equals(version, process.version())) {
            return process;
        }
        return null;
    }

    Collection<String> processIds();

    /**
     * Every registered definition: all the versions of each process id, and the default definition of each id
     * even when it is created lazily and therefore not part of {@link #processes()} yet.
     */
    default Collection<Process<? extends Model>> definitions() {
        Map<String, Process<? extends Model>> definitions = new LinkedHashMap<>();
        for (Process<? extends Model> process : processes()) {
            definitions.put(process.id() + "@" + process.version(), process);
        }
        for (String processId : processIds()) {
            Process<? extends Model> process = processById(processId);
            if (process != null) {
                definitions.putIfAbsent(process.id() + "@" + process.version(), process);
            }
        }
        return definitions.values();
    }

    Collection<Process<? extends Model>> processes();

    default void activate() {

    }

    default void deactivate() {

    }
}
