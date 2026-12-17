package io.quarkiverse.authzenenforcer.deployment;

import io.quarkiverse.authzenenforcer.runtime.AuthZenHttpSecurityPolicy;
import io.quarkiverse.authzenenforcer.runtime.EnforcerProducer;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.FeatureBuildItem;

class AuthzenEnforcerProcessor {

    private static final String FEATURE = "authzen-enforcer";

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem(FEATURE);
    }

    @BuildStep
    AdditionalBeanBuildItem beans() {
        // Quarkus looks policies up by type at runtime, so no injection point keeps the beans
        return AdditionalBeanBuildItem.builder()
                .addBeanClasses(EnforcerProducer.class, AuthZenHttpSecurityPolicy.class)
                .setUnremovable()
                .build();
    }
}
