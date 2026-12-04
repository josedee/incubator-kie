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
package $Package$;

@org.springframework.web.context.annotation.ApplicationScope
@org.springframework.stereotype.Component
public class Processes implements org.kie.kogito.process.Processes {

    @org.springframework.beans.factory.annotation.Autowired
    java.util.Collection<org.kie.kogito.process.Process<? extends org.kie.kogito.Model>> processes;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    org.kie.kogito.process.ProcessDefinitionResolver definitionResolver;

    private java.util.Map<String, java.util.Map<String, org.kie.kogito.process.Process<? extends org.kie.kogito.Model>>> mappedProcesses = new java.util.HashMap<>();

    @jakarta.annotation.PostConstruct
    public void setup() {
        for (org.kie.kogito.process.Process<? extends org.kie.kogito.Model> process : processes) {
            mappedProcesses.computeIfAbsent(process.id(), id -> new java.util.HashMap<>()).put(process.version(), process);
        }
    }

    public org.kie.kogito.process.Process<? extends org.kie.kogito.Model> processById(String processId) {
        java.util.Map<String, org.kie.kogito.process.Process<? extends org.kie.kogito.Model>> versions = mappedProcesses.get(processId);
        if (versions == null || versions.isEmpty()) {
            return null;
        }
        if (versions.size() == 1) {
            return versions.values().iterator().next();
        }
        if (definitionResolver != null) {
            return definitionResolver.defaultDefinition(processId, java.util.List.copyOf(versions.values()));
        }
        throw new IllegalStateException("Process '" + processId + "' has " + versions.size() + " versions and no " + org.kie.kogito.process.ProcessDefinitionResolver.class.getName() + " to select the default one");
    }

    public org.kie.kogito.process.Process<? extends org.kie.kogito.Model> processById(String processId, String version) {
        if (version == null) {
            return processById(processId);
        }
        java.util.Map<String, org.kie.kogito.process.Process<? extends org.kie.kogito.Model>> versions = mappedProcesses.get(processId);
        return versions == null ? null : versions.get(version);
    }

    public java.util.Collection<String> processIds() {
        return mappedProcesses.keySet();
    }

    public java.util.Collection<org.kie.kogito.process.Process<? extends org.kie.kogito.Model>> processes() {
        return mappedProcesses.values().stream().flatMap(versions -> versions.values().stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }
}
