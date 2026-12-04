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
package org.jbpm.bpmn2;

import org.jbpm.bpmn2.support.InMemoryProcessInstancesFactory;
import org.jbpm.process.core.datatype.impl.type.StringDataType;
import org.jbpm.ruleflow.core.RuleFlowProcess;
import org.jbpm.ruleflow.core.RuleFlowProcessFactory;
import org.jbpm.ruleflow.core.WorkflowElementIdentifierFactory;
import org.junit.jupiter.api.Test;
import org.kie.api.definition.process.WorkflowElementIdentifier;
import org.kie.kogito.Application;
import org.kie.kogito.Model;
import org.kie.kogito.internal.process.runtime.KogitoProcessInstance;
import org.kie.kogito.process.Process;
import org.kie.kogito.process.ProcessInstance;
import org.kie.kogito.process.Processes;
import org.kie.kogito.process.SignalFactory;
import org.kie.kogito.process.bpmn2.BpmnProcesses;
import org.kie.kogito.process.bpmn2.StaticApplicationAssembler;
import org.kie.kogito.process.impl.StaticProcessConfig;

import static org.assertj.core.api.Assertions.assertThat;

class BpmnProcessesVersionTest {

    private static final String PROCESS_ID = "org.jbpm.versioned";

    private static final WorkflowElementIdentifier ONE = WorkflowElementIdentifierFactory.fromExternalFormat("one");
    private static final WorkflowElementIdentifier TWO = WorkflowElementIdentifierFactory.fromExternalFormat("two");
    private static final WorkflowElementIdentifier THREE = WorkflowElementIdentifierFactory.fromExternalFormat("three");

    private static RuleFlowProcess process(String id, String version) {
        return RuleFlowProcessFactory.createProcess(id)
                .name("Versioned")
                .version(version)
                .packageName("org.jbpm")
                .startNode(ONE).name("Start").done()
                .endNode(TWO).name("End").done()
                .connection(ONE, TWO)
                .validate()
                .getProcess();
    }

    /**
     * Start, then waits for the "go" signal, then End. An instance stays active until it receives the signal.
     */
    private static RuleFlowProcess waitingProcess(String id, String version) {
        return RuleFlowProcessFactory.createProcess(id)
                .name("Waiting")
                .version(version)
                .packageName("org.jbpm")
                .variable("eventData", new StringDataType())
                .startNode(ONE).name("Start").done()
                .eventNode(TWO).name("Wait").eventType("go").variableName("eventData").done()
                .endNode(THREE).name("End").done()
                .connection(ONE, TWO)
                .connection(TWO, THREE)
                .validate()
                .getProcess();
    }

    private static Processes processes(RuleFlowProcess... definitions) {
        Application application = StaticApplicationAssembler.instance().newStaticApplication(
                new InMemoryProcessInstancesFactory(),
                StaticProcessConfig.newStaticProcessConfigBuilder().build(),
                definitions);
        return application.get(Processes.class);
    }

    @Test
    void definitionsSharingAnIdAreAllRegistered() {
        Processes processes = processes(process(PROCESS_ID, "1.0.0"), process(PROCESS_ID, "2.1.0"));

        assertThat(processes.processIds()).containsExactly(PROCESS_ID);
        assertThat(processes.processes()).extracting(Process::version).containsExactlyInAnyOrder("1.0.0", "2.1.0");
    }

    @Test
    void lookupByIdAndVersionReturnsThatVersion() {
        Processes processes = processes(process(PROCESS_ID, "1.0.0"), process(PROCESS_ID, "2.1.0"));

        assertThat(processes.processById(PROCESS_ID, "1.0.0").version()).isEqualTo("1.0.0");
        assertThat(processes.processById(PROCESS_ID, "2.1.0").version()).isEqualTo("2.1.0");
        assertThat(processes.processById(PROCESS_ID, "3.0.0")).isNull();
        assertThat(processes.processById("unknown", "1.0.0")).isNull();
    }

    @Test
    void unversionedLookupDefaultsToMostRecentlyRegistered() {
        Processes processes = processes(process(PROCESS_ID, "1.0.0"), process(PROCESS_ID, "2.1.0"));

        assertThat(processes.processById(PROCESS_ID).version()).isEqualTo("2.1.0");
        assertThat(processes.processById(PROCESS_ID, null).version()).isEqualTo("2.1.0");
    }

    @Test
    void unversionedLookupUsesTheDefinitionResolverWhenSet() {
        RuleFlowProcess v1 = process(PROCESS_ID, "1.0.0");
        RuleFlowProcess v2 = process(PROCESS_ID, "2.1.0");
        Application application = StaticApplicationAssembler.instance().newStaticApplication(
                new InMemoryProcessInstancesFactory(), StaticProcessConfig.newStaticProcessConfigBuilder().build(), v1, v2);
        BpmnProcesses processes = (BpmnProcesses) application.get(Processes.class);

        processes.setDefinitionResolver((id, definitions) -> definitions.stream().filter(p -> "1.0.0".equals(p.version())).findFirst().orElseThrow());

        assertThat(processes.processById(PROCESS_ID).version()).isEqualTo("1.0.0");
        assertThat(processes.processById(PROCESS_ID, "2.1.0").version()).isEqualTo("2.1.0");
    }

    @Test
    void singleVersionBehavesAsBefore() {
        Processes processes = processes(process(PROCESS_ID, "1"));

        assertThat(processes.processById(PROCESS_ID).version()).isEqualTo("1");
        assertThat(processes.processById(PROCESS_ID, "1")).isNotNull();
        assertThat(processes.processById(PROCESS_ID, "2")).isNull();
        assertThat(processes.processById("unknown")).isNull();
    }

    @Test
    void instanceStaysBoundToItsVersionWhileAnotherVersionIsTheDefault() {
        Processes processes = processes(waitingProcess(PROCESS_ID, "1.0.0"), waitingProcess(PROCESS_ID, "2.1.0"));
        assertThat(processes.processById(PROCESS_ID).version()).isEqualTo("2.1.0");

        Process<? extends Model> v1 = processes.processById(PROCESS_ID, "1.0.0");
        Process<? extends Model> v2 = processes.processById(PROCESS_ID, "2.1.0");
        ProcessInstance<? extends Model> created = v1.createInstance(v1.createModel());
        created.start();
        String id = created.id();
        assertThat(created.status()).isEqualTo(KogitoProcessInstance.STATE_ACTIVE);

        // the instance is reloaded from its persisted bytes, as it would be after a restart
        ProcessInstance<? extends Model> reloaded = v1.instances().findById(id).orElseThrow();
        assertThat(reloaded.process().version()).isEqualTo("1.0.0");
        assertThat(reloaded.status()).isEqualTo(KogitoProcessInstance.STATE_ACTIVE);

        // the other version does not own it
        assertThat(v2.instances().findById(id)).isEmpty();

        // lookup by instance id finds the version that owns it, not the default
        assertThat(processes.processByProcessInstanceId(id)).hasValueSatisfying(p -> assertThat(p.version()).isEqualTo("1.0.0"));

        // it keeps running to completion on its own version
        reloaded.send(SignalFactory.of("go", "payload"));
        assertThat(reloaded.status()).isEqualTo(KogitoProcessInstance.STATE_COMPLETED);
        // completed instances are removed from the store
        assertThat(v1.instances().findById(id)).isEmpty();
    }

}
