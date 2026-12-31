package io.github.mfortunat.gerygone.spring;

import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.Unsanitised;
import io.github.mfortunat.gerygone.jackson3.GerygoneModule;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.NativeDetector;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.util.ClassUtils;
import tools.jackson.databind.json.JsonMapper;

/** Finds annotated classes in the application's packages and stops the application if one cannot be honoured. */
final class StartupValidator implements SmartInitializingSingleton {

    private final List<String> packages;
    private final ResourceLoader resources;
    private final GerygoneModule module;
    private final ObjectProvider<JsonMapper> mapper;

    StartupValidator(
            List<String> packages, ResourceLoader resources, GerygoneModule module, ObjectProvider<JsonMapper> mapper) {
        this.packages = packages;
        this.resources = resources;
        this.module = module;
        this.mapper = mapper;
    }

    @Override
    public void afterSingletonsInstantiated() {
        var jsonMapper = mapper.getIfAvailable();
        // A native image has no class files to scan.
        if (jsonMapper == null || NativeDetector.inNativeImage()) {
            return;
        }
        var scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                return true;
            }
        };
        scanner.setResourceLoader(resources);
        scanner.addIncludeFilter((reader, factory) -> mentionsAnnotation(reader));
        var types = new ArrayList<Class<?>>();
        for (var name : packages) {
            for (var definition : scanner.findCandidateComponents(name)) {
                types.add(ClassUtils.resolveClassName(definition.getBeanClassName(), resources.getClassLoader()));
            }
        }
        module.validate(jsonMapper, types);
    }

    /** Spring's metadata does not list annotated fields, but their annotation types are named in the class file. */
    private static boolean mentionsAnnotation(MetadataReader reader) throws IOException {
        var content = reader.getResource().getContentAsString(StandardCharsets.ISO_8859_1);
        return content.contains(Sanitised.class.descriptorString()) || content.contains(Unsanitised.class.descriptorString());
    }
}
