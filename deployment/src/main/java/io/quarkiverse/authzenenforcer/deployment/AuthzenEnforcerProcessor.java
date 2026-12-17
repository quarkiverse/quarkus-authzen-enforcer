package io.quarkiverse.authzenenforcer.deployment;

import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.FeatureBuildItem;

class AuthzenEnforcerProcessor {

    private static final String FEATURE = "authzen-enforcer";

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem(FEATURE);
    }
}
