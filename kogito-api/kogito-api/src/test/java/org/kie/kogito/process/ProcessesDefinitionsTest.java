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
import java.util.List;

import org.junit.jupiter.api.Test;
import org.kie.kogito.Model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProcessesDefinitionsTest {

    @SuppressWarnings("unchecked")
    private static Process<? extends Model> definition(String id, String version) {
        Process<? extends Model> process = mock(Process.class);
        when(process.id()).thenReturn(id);
        when(process.version()).thenReturn(version);
        return process;
    }

    private static Processes processes(Collection<Process<? extends Model>> all, Process<? extends Model> defaultDefinition) {
        return new Processes() {
            @Override
            public Process<? extends Model> processById(String processId) {
                return defaultDefinition;
            }

            @Override
            public Collection<String> processIds() {
                return List.of(defaultDefinition.id());
            }

            @Override
            public Collection<Process<? extends Model>> processes() {
                return all;
            }
        };
    }

    @Test
    void definitionsIncludeEveryVersion() {
        Process<? extends Model> v1 = definition("hiring", "1.0.0");
        Process<? extends Model> v2 = definition("hiring", "2.1.0");

        assertThat(processes(List.of(v1, v2), v2).definitions()).containsExactlyInAnyOrder(v1, v2);
    }

    @Test
    void definitionsIncludeTheDefaultDefinitionWhenItIsNotListedYet() {
        Process<? extends Model> lazy = definition("hiring", "1.0.0");

        assertThat(processes(List.of(), lazy).definitions()).containsExactly(lazy);
    }
}
