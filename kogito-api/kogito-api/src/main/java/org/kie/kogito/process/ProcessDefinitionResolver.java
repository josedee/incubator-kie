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

import org.kie.kogito.Model;

/**
 * Extension point that decides which definition answers an unversioned lookup ({@link Processes#processById(String)})
 * when several definitions share the same process id and differ only in version.
 * <p>
 * Lookups that carry a version ({@link Processes#processById(String, String)}) never use this resolver.
 */
public interface ProcessDefinitionResolver {

    /**
     * @param processId the process id being looked up
     * @param definitions all the definitions registered for {@code processId}, in registration order. Never empty.
     * @return the definition to use when the caller did not specify a version
     */
    Process<? extends Model> defaultDefinition(String processId, Collection<Process<? extends Model>> definitions);
}
