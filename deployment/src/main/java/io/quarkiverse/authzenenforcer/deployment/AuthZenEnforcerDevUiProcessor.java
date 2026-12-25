package io.quarkiverse.authzenenforcer.deployment;

import io.quarkiverse.authzenenforcer.runtime.dev.AuthZenEnforcerJsonRpcService;
import io.quarkiverse.authzenenforcer.runtime.dev.RecentDecisions;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.deployment.IsLocalDevelopment;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.devjsonrpc.spi.JsonRPCProvidersBuildItem;
import io.quarkus.devui.spi.page.CardPageBuildItem;
import io.quarkus.devui.spi.page.Page;

/**
 * The Dev UI pages of the extension, only in local dev mode: the protected routes with what their requests are inferred
 * to, the PDP with the state of the client, and the last decisions.
 */
class AuthZenEnforcerDevUiProcessor {

    @BuildStep(onlyIf = IsLocalDevelopment.class)
    CardPageBuildItem pages() {
        CardPageBuildItem card = new CardPageBuildItem();
        card.addPage(Page.webComponentPageBuilder()
                .title("Routes")
                .icon("font-awesome-solid:route")
                .componentLink("qwc-authzen-enforcer-routes.js"));
        card.addPage(Page.webComponentPageBuilder()
                .title("PDP")
                .icon("font-awesome-solid:scale-balanced")
                .componentLink("qwc-authzen-enforcer-pdp.js"));
        card.addPage(Page.webComponentPageBuilder()
                .title("Recent decisions")
                .icon("font-awesome-solid:list-check")
                .componentLink("qwc-authzen-enforcer-decisions.js"));
        return card;
    }

    @BuildStep(onlyIf = IsLocalDevelopment.class)
    void services(BuildProducer<JsonRPCProvidersBuildItem> services, BuildProducer<AdditionalBeanBuildItem> beans) {
        services.produce(new JsonRPCProvidersBuildItem(AuthZenEnforcerJsonRpcService.class));
        // A listener of the enforcer, which the reserve beans combine with the other PepListener beans
        beans.produce(AdditionalBeanBuildItem.unremovableOf(RecentDecisions.class));
    }
}
