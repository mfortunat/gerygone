package io.github.mfortunat.gerygone.quarkus3.deployment;

import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.Unsanitised;
import io.github.mfortunat.gerygone.jackson2.GerygoneModule;
import io.github.mfortunat.gerygone.quarkus3.GerygoneCustomizer;
import io.github.mfortunat.gerygone.quarkus3.GerygoneProducer;
import io.github.mfortunat.gerygone.quarkus3.GerygoneRecorder;
import io.github.mfortunat.gerygone.spi.TextCheck;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.arc.deployment.BeanContainerBuildItem;
import io.quarkus.arc.deployment.UnremovableBeanBuildItem;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.ExecutionTime;
import io.quarkus.deployment.annotations.Record;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ServiceProviderBuildItem;
import io.quarkus.deployment.recording.RecorderContext;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jboss.jandex.AnnotationTarget;

class GerygoneProcessor {

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem("gerygone-quarkus3");
    }

    @BuildStep
    AdditionalBeanBuildItem beans() {
        return AdditionalBeanBuildItem.builder()
                .addBeanClasses(GerygoneProducer.class, GerygoneCustomizer.class)
                .setUnremovable()
                .build();
    }

    @BuildStep
    UnremovableBeanBuildItem module() {
        return UnremovableBeanBuildItem.beanTypes(GerygoneModule.class);
    }

    @BuildStep
    ServiceProviderBuildItem checks() {
        return ServiceProviderBuildItem.allProvidersFromClassPath(TextCheck.class.getName());
    }

    @BuildStep
    void reflection(CombinedIndexBuildItem index, BuildProducer<ReflectiveClassBuildItem> reflective) {
        var names = annotatedClasses(index);
        if (!names.isEmpty()) {
            reflective.produce(ReflectiveClassBuildItem.builder(names.toArray(String[]::new)).methods().fields().build());
        }
    }

    @BuildStep
    @Record(ExecutionTime.RUNTIME_INIT)
    void validate(GerygoneRecorder recorder, RecorderContext context, CombinedIndexBuildItem index, BeanContainerBuildItem beans) {
        var types = annotatedClasses(index).stream().<Class<?>>map(context::classProxy).collect(Collectors.toList());
        recorder.validate(types);
    }

    private static Set<String> annotatedClasses(CombinedIndexBuildItem index) {
        return Stream.of(Sanitised.class, Unsanitised.class)
                .flatMap(annotation -> index.getIndex().getAnnotations(annotation).stream())
                .map(instance -> declaringClass(instance.target()))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static String declaringClass(AnnotationTarget target) {
        var declaring = switch (target.kind()) {
            case CLASS -> target.asClass();
            case FIELD -> target.asField().declaringClass();
            case METHOD -> target.asMethod().declaringClass();
            case METHOD_PARAMETER -> target.asMethodParameter().method().declaringClass();
            case RECORD_COMPONENT -> target.asRecordComponent().declaringClass();
            case TYPE -> throw new IllegalStateException("Not a declaration: " + target);
        };
        return declaring.name().toString();
    }
}
