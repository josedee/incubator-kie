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
package org.kie.kogito.process.bpmn2;

import java.util.*;

import org.kie.kogito.Model;
import org.kie.kogito.process.Process;
import org.kie.kogito.process.ProcessDefinitionResolver;
import org.kie.kogito.process.ProcessInstanceReadMode;
import org.kie.kogito.process.ProcessInstancesFactory;
import org.kie.kogito.process.Processes;
import org.kie.kogito.process.impl.AbstractProcess;

public class BpmnProcesses implements Processes {

    /**
     * Definitions by process id and then by version, in registration order.
     */
    private Map<String, Map<String, Process<? extends Model>>> mappedProcesses = new LinkedHashMap<>();

    private ProcessInstancesFactory processInstancesFactory;

    private ProcessDefinitionResolver definitionResolver;

    public void setProcessInstancesFactory(ProcessInstancesFactory processInstancesFactory) {
        this.processInstancesFactory = processInstancesFactory;
    }

    /**
     * Sets the resolver deciding which version answers an unversioned lookup. When none is set, the most recently
     * registered definition of the id is used.
     */
    public void setDefinitionResolver(ProcessDefinitionResolver definitionResolver) {
        this.definitionResolver = definitionResolver;
    }

    public BpmnProcesses addProcess(Process<? extends Model> process) {
        Map<String, Process<? extends Model>> versions = mappedProcesses.computeIfAbsent(process.id(), id -> new LinkedHashMap<>());
        // re-adding an existing (id, version) replaces it and makes it the most recent one
        versions.remove(process.version());
        versions.put(process.version(), process);
        ((AbstractProcess) process).setProcessInstancesFactory(processInstancesFactory);
        process.activate();
        return this;
    }

    @Override
    public Process<? extends Model> processById(String processId) {
        Map<String, Process<? extends Model>> versions = mappedProcesses.get(processId);
        if (versions == null || versions.isEmpty()) {
            return null;
        }
        if (definitionResolver != null) {
            return definitionResolver.defaultDefinition(processId, List.copyOf(versions.values()));
        }
        return versions.values().stream().reduce((first, last) -> last).orElse(null);
    }

    @Override
    public Process<? extends Model> processById(String processId, String version) {
        if (version == null) {
            return processById(processId);
        }
        Map<String, Process<? extends Model>> versions = mappedProcesses.get(processId);
        return versions == null ? null : versions.get(version);
    }

    @Override
    public Optional<Process<? extends Model>> processByProcessInstanceId(String processInstanceId) {
        return processes().stream()
                .filter(process -> process.instances().findById(processInstanceId, ProcessInstanceReadMode.READ_ONLY).isPresent())
                .findFirst();
    }

    @Override
    public Collection<String> processIds() {
        return mappedProcesses.keySet();
    }

    @Override
    public Collection<Process<? extends Model>> processes() {
        return mappedProcesses.values().stream().flatMap(versions -> versions.values().stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Override
    public int hashCode() {
        return Objects.hash(mappedProcesses.keySet());
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null)
            return false;
        if (getClass() != obj.getClass())
            return false;
        BpmnProcesses other = (BpmnProcesses) obj;
        return Objects.equals(mappedProcesses, other.mappedProcesses);
    }

}
