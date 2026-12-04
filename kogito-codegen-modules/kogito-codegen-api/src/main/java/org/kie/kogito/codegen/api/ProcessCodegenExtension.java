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
package org.kie.kogito.codegen.api;

import java.util.Collection;
import java.util.List;

import org.kie.kogito.codegen.api.context.KogitoBuildContext;
import org.kie.kogito.internal.process.runtime.KogitoWorkflowProcess;

/**
 * Extension point loaded through {@link java.util.ServiceLoader} that lets downstream modules customize how
 * process definitions are identified at code generation time.
 * <p>
 * By default a process definition is identified by its id only, so two definitions sharing an id are rejected
 * as duplicates. An extension may return a richer key (for example id plus version) so that definitions
 * sharing an id can be generated side by side.
 */
public interface ProcessCodegenExtension {

    /**
     * Called once, before any other method, with every definition of the build. It lets the extension take decisions
     * that depend on all the definitions, such as which definition is the default one for an id.
     *
     * @param context the build context, which gives access to the application properties
     * @param processes all the parsed process definitions
     */
    default void init(KogitoBuildContext context, Collection<KogitoWorkflowProcess> processes) {
    }

    /**
     * @param process the parsed process definition
     * @return the key that uniquely identifies the definition. Two definitions with an equal key are duplicates and
     *         fail code generation. The default implementation returns the process id.
     */
    default String definitionKey(KogitoWorkflowProcess process) {
        return process.getId();
    }

    /**
     * Generated class names are derived from the process id, so definitions sharing an id and a package would generate
     * the same classes. An extension can return a different package for each definition to keep them apart.
     *
     * @param process the parsed process definition
     * @return the package the classes of the definition are generated in. The default implementation keeps the package
     *         declared by the definition.
     */
    default String packageName(KogitoWorkflowProcess process) {
        return process.getPackageName();
    }

    /**
     * The generated {@code Process} is a named bean, and the REST resource injects it by that name, so definitions
     * sharing an id need different names.
     *
     * @param process the parsed process definition
     * @return the bean name of the generated process. The default implementation returns the process id.
     */
    default String beanName(KogitoWorkflowProcess process) {
        return process.getId();
    }

    /**
     * The JSON schemas of a process are written to files named after the process id, so definitions sharing an id would
     * overwrite each other's schemas. The generated process input and task models record this value, and it names the
     * schema files. The runtime loads the schema by the same name, and falls back to the process id when none exists.
     *
     * @param process the parsed process definition
     * @return the id that names the JSON schemas of the definition. The default implementation returns the process id.
     */
    default String schemaId(KogitoWorkflowProcess process) {
        return process.getId();
    }

    /**
     * A message start event is fed by one channel, and a channel delivers to one consumer, so only one definition of an
     * id can consume the messages that start it. Message producers are not affected.
     *
     * @param process the parsed process definition
     * @return whether the definition gets the consumers of its message start events. The default implementation
     *         returns {@code true}.
     */
    default boolean consumesStartMessages(KogitoWorkflowProcess process) {
        return true;
    }

    /**
     * One REST resource class is generated for each returned path, all of them bound to the same definition. The first
     * path keeps the standard resource class and operation ids. Every other path gets a resource class and operation
     * ids suffixed with the sanitized path, so they stay unique.
     *
     * @param process the parsed process definition
     * @return the root paths of the REST resources, each starting with {@code /}. The default implementation returns the
     *         simple name of the process id.
     */
    default List<String> restPaths(KogitoWorkflowProcess process) {
        String id = process.getId();
        return List.of("/" + id.substring(id.lastIndexOf('.') + 1));
    }
}
