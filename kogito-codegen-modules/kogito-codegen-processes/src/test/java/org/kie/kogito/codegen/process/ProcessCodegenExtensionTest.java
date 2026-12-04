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
package org.kie.kogito.codegen.process;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kie.kogito.codegen.api.ProcessCodegenExtension;
import org.kie.kogito.codegen.api.context.KogitoBuildContext;
import org.kie.kogito.codegen.api.context.impl.MockQuarkusKogitoBuildContext;
import org.kie.kogito.codegen.api.context.impl.QuarkusKogitoBuildContext;
import org.kie.kogito.codegen.core.io.CollectedResourceProducer;
import org.kie.kogito.internal.process.runtime.KogitoWorkflowProcess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProcessCodegenExtensionTest {

    private static final Path BASE_PATH = Paths.get("src/test/resources/").toAbsolutePath();
    private static final Path VERSIONED_1 = BASE_PATH.resolve("multiversion/versioned_1.bpmn");
    private static final Path VERSIONED_2 = BASE_PATH.resolve("multiversion/versioned_2.bpmn");

    /**
     * Keys definitions by id and version.
     */
    public static class IdAndVersionExtension implements ProcessCodegenExtension {

        @Override
        public String definitionKey(KogitoWorkflowProcess process) {
            return process.getId() + "@" + process.getVersion();
        }
    }

    public static class OtherExtension implements ProcessCodegenExtension {
    }

    @Test
    void sameIdAndDifferentVersionIsRejectedWithoutExtension() {
        KogitoBuildContext context = QuarkusKogitoBuildContext.builder().build();

        assertThatThrownBy(() -> ProcessCodegen.ofCollectedResources(context,
                CollectedResourceProducer.fromFiles(BASE_PATH, VERSIONED_1.toFile(), VERSIONED_2.toFile())))
                        .isInstanceOf(ProcessCodegenException.class)
                        .hasMessageContaining("Duplicated item found with id versioned");
    }

    @Test
    void sameIdAndDifferentVersionIsAcceptedWithExtension(@TempDir Path tmp) throws IOException {
        KogitoBuildContext context = contextRegistering(tmp, IdAndVersionExtension.class);

        ProcessCodegen codegen = ProcessCodegen.ofCollectedResources(context,
                CollectedResourceProducer.fromFiles(BASE_PATH, VERSIONED_1.toFile(), VERSIONED_2.toFile()));

        assertThat(codegen.processes())
                .extracting(p -> p.getId() + "@" + p.getVersion())
                .containsExactlyInAnyOrder("versioned@1.0.0", "versioned@2.1.0");
    }

    @Test
    void sameIdAndSameVersionIsRejectedWithExtension(@TempDir Path tmp) throws IOException {
        KogitoBuildContext context = contextRegistering(tmp, IdAndVersionExtension.class);

        assertThatThrownBy(() -> ProcessCodegen.ofCollectedResources(context,
                CollectedResourceProducer.fromFiles(BASE_PATH, VERSIONED_1.toFile(), VERSIONED_1.toFile())))
                        .isInstanceOf(ProcessCodegenException.class)
                        .hasMessageContaining("Duplicated item found with id versioned@1.0.0");
    }

    /**
     * Keys definitions by id and version and generates each one in its own package.
     */
    public static class PackagePerVersionExtension extends IdAndVersionExtension {

        @Override
        public String packageName(KogitoWorkflowProcess process) {
            return process.getPackageName() + ".v" + process.getVersion().replace('.', '_');
        }
    }

    @Test
    void definitionsSharingAnIdGenerateDistinctFilesWhenTheExtensionChangesThePackage(@TempDir Path tmp) throws IOException {
        KogitoBuildContext context = contextRegistering(tmp, PackagePerVersionExtension.class);

        ProcessCodegen codegen = ProcessCodegen.ofCollectedResources(context,
                CollectedResourceProducer.fromFiles(BASE_PATH, VERSIONED_1.toFile(), VERSIONED_2.toFile()));

        assertThat(codegen.generate())
                .extracting(f -> f.relativePath())
                .filteredOn(path -> path.endsWith("VersionedProcess.java") || path.endsWith("VersionedModel.java"))
                .containsExactlyInAnyOrder(
                        "com/example/v1_0_0/VersionedProcess.java",
                        "com/example/v2_1_0/VersionedProcess.java",
                        "com/example/v1_0_0/VersionedModel.java",
                        "com/example/v2_1_0/VersionedModel.java");
    }

    /**
     * Gives each version its own bean name and REST path, and exposes the highest one also on the unversioned path.
     */
    public static class VersionedRoutesExtension extends PackagePerVersionExtension {

        static final java.util.List<String> INIT_PROCESSES = new java.util.ArrayList<>();

        @Override
        public void init(KogitoBuildContext context, java.util.Collection<KogitoWorkflowProcess> processes) {
            INIT_PROCESSES.clear();
            processes.forEach(p -> INIT_PROCESSES.add(p.getId() + "@" + p.getVersion()));
        }

        @Override
        public String beanName(KogitoWorkflowProcess process) {
            return process.getId() + "@" + process.getVersion();
        }

        @Override
        public java.util.List<String> restPaths(KogitoWorkflowProcess process) {
            String versioned = "/" + process.getId() + "/versions/" + process.getVersion();
            return "2.1.0".equals(process.getVersion()) ? java.util.List.of(versioned, "/" + process.getId()) : java.util.List.of(versioned);
        }
    }

    @Test
    void extensionControlsBeanNamesAndRestPaths(@TempDir Path tmp) throws IOException {
        java.util.Properties properties = new java.util.Properties();
        properties.setProperty("kogito.faultToleranceEnabled", "false");
        KogitoBuildContext context = contextRegistering(tmp, MockQuarkusKogitoBuildContext.builder().withApplicationProperties(properties), VersionedRoutesExtension.class);

        ProcessCodegen codegen = ProcessCodegen.ofCollectedResources(context,
                CollectedResourceProducer.fromFiles(BASE_PATH, VERSIONED_1.toFile(), VERSIONED_2.toFile()));
        java.util.Map<String, String> sources = new java.util.HashMap<>();
        codegen.generate().forEach(f -> sources.put(f.relativePath(), new String(f.contents())));

        assertThat(VersionedRoutesExtension.INIT_PROCESSES).containsExactlyInAnyOrder("versioned@1.0.0", "versioned@2.1.0");

        assertThat(sources.keySet()).filteredOn(p -> p.contains("VersionedResource")).containsExactlyInAnyOrder(
                "com/example/v1_0_0/VersionedResource_1_0_0.java",
                "com/example/v2_1_0/VersionedResource_2_1_0.java",
                "com/example/v2_1_0/VersionedResource_2_1_0__versioned.java");

        assertThat(sources.get("com/example/v1_0_0/VersionedResource_1_0_0.java"))
                .contains("@Path(\"/versioned/versions/1.0.0\")")
                .contains("Named(\"versioned@1.0.0\")")
                .contains("createProcessInstance_versioned_1_0_0\"");
        assertThat(sources.get("com/example/v2_1_0/VersionedResource_2_1_0.java"))
                .contains("@Path(\"/versioned/versions/2.1.0\")")
                .contains("Named(\"versioned@2.1.0\")")
                .contains("createProcessInstance_versioned_2_1_0\"");
        assertThat(sources.get("com/example/v2_1_0/VersionedResource_2_1_0__versioned.java"))
                .contains("@Path(\"/versioned\")")
                .contains("Named(\"versioned@2.1.0\")")
                .contains("createProcessInstance_versioned_2_1_0__versioned");
        assertThat(sources.get("com/example/v1_0_0/VersionedProcess.java")).contains("Named(\"versioned@1.0.0\")");
        assertThat(sources.get("com/example/v2_1_0/VersionedProcess.java")).contains("Named(\"versioned@2.1.0\")");
    }

    @Test
    void definitionsSharingAnIdCollideWhenThePackageIsNotChanged(@TempDir Path tmp) throws IOException {
        KogitoBuildContext context = contextRegistering(tmp, IdAndVersionExtension.class);

        ProcessCodegen codegen = ProcessCodegen.ofCollectedResources(context,
                CollectedResourceProducer.fromFiles(BASE_PATH, VERSIONED_1.toFile(), VERSIONED_2.toFile()));

        assertThat(codegen.generate())
                .extracting(f -> f.relativePath())
                .filteredOn(path -> path.endsWith("VersionedProcess.java"))
                .hasSize(1);
    }

    /**
     * Only the first definition consumes the messages that start the process, and each one records its own schema id.
     */
    public static class SingleConsumerExtension extends PackagePerVersionExtension {

        static String consumingVersion;

        @Override
        public boolean consumesStartMessages(KogitoWorkflowProcess process) {
            return consumingVersion.equals(process.getVersion());
        }

        @Override
        public String schemaId(KogitoWorkflowProcess process) {
            return process.getId() + "@" + process.getVersion();
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({ "1.0,v1_0", "2.0,v2_0" })
    void onlyTheDefinitionChosenByTheExtensionConsumesStartMessages(String version, String packageSegment, @TempDir Path tmp) throws IOException {
        SingleConsumerExtension.consumingVersion = version;
        java.util.Properties properties = new java.util.Properties();
        properties.setProperty("kogito.faultToleranceEnabled", "false");
        properties.setProperty("kogito.addon.cloudevents.kafka.kogito_outgoing_stream", "test-out");
        properties.setProperty("kogito.addon.cloudevents.kafka.kogito_incoming_stream", "test-in");
        KogitoBuildContext context = contextRegistering(tmp, MockQuarkusKogitoBuildContext.builder().withApplicationProperties(properties), SingleConsumerExtension.class);

        ProcessCodegen codegen = ProcessCodegen.ofCollectedResources(context,
                CollectedResourceProducer.fromFiles(BASE_PATH,
                        BASE_PATH.resolve("multiversion/message_1.bpmn2").toFile(),
                        BASE_PATH.resolve("multiversion/message_2.bpmn2").toFile()));

        assertThat(codegen.generate())
                .extracting(f -> f.relativePath())
                .filteredOn(path -> path.contains("MessageConsumer"))
                .hasSize(1)
                .allMatch(path -> path.contains(packageSegment));
    }

    @Test
    void moreThanOneExtensionIsRejected(@TempDir Path tmp) throws IOException {
        KogitoBuildContext context = contextRegistering(tmp, IdAndVersionExtension.class, OtherExtension.class);

        assertThatThrownBy(() -> ProcessCodegen.ofCollectedResources(context,
                CollectedResourceProducer.fromFiles(BASE_PATH, VERSIONED_1.toFile())))
                        .isInstanceOf(ProcessCodegenException.class)
                        .hasMessageContaining("Only one " + ProcessCodegenExtension.class.getName());
    }

    @SafeVarargs
    private static KogitoBuildContext contextRegistering(Path tmp, Class<? extends ProcessCodegenExtension>... extensions) throws IOException {
        return contextRegistering(tmp, QuarkusKogitoBuildContext.builder(), extensions);
    }

    @SafeVarargs
    private static KogitoBuildContext contextRegistering(Path tmp, KogitoBuildContext.Builder builder, Class<? extends ProcessCodegenExtension>... extensions) throws IOException {
        Path services = Files.createDirectories(tmp.resolve("META-INF/services"));
        StringBuilder content = new StringBuilder();
        for (Class<? extends ProcessCodegenExtension> extension : extensions) {
            content.append(extension.getName()).append('\n');
        }
        Files.writeString(services.resolve(ProcessCodegenExtension.class.getName()), content.toString());
        ClassLoader classLoader = new URLClassLoader(new URL[] { tmp.toUri().toURL() }, Thread.currentThread().getContextClassLoader());
        return builder.withClassLoader(classLoader).build();
    }
}
