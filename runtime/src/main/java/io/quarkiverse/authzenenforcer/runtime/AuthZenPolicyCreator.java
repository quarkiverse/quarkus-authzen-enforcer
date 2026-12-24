package io.quarkiverse.authzenenforcer.runtime;

import jakarta.ws.rs.core.UriInfo;

import io.github.authzenenforcer.core.enforce.Enforcer;
import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import io.quarkus.vertx.http.runtime.security.HttpSecurityPolicy;

/**
 * Creates the policy {@code authzen:<name>} that the build registers for each such name the application binds, with
 * the explicit values of {@code quarkus.authzen-enforcer.policies.<name>.*}. For the build of the extension only.
 */
public final class AuthZenPolicyCreator implements BeanCreator<HttpSecurityPolicy> {

    /** The parameter that holds the name after {@code authzen:}. */
    public static final String POLICY = "policy";

    /** The prefix of the names of these policies. */
    public static final String PREFIX = AuthZenHttpSecurityPolicy.NAME + ":";

    /**
     * Returns the message for a policy without values.
     *
     * @param policy the name after {@code authzen:}
     * @param endpoint what is bound to it
     * @return the message
     */
    static String missingValues(String policy, String endpoint) {
        return "The policy " + PREFIX + policy + " has no values in quarkus.authzen-enforcer.policies." + policy
                + ", but " + endpoint + " is bound to it; bind it to the policy " + AuthZenHttpSecurityPolicy.NAME
                + " for the inferred request alone";
    }

    @Override
    public HttpSecurityPolicy create(SyntheticCreationalContext<HttpSecurityPolicy> context) {
        String policy = (String) context.getParams().get(POLICY);
        AuthZenEnforcerConfig config = context.getInjectedReference(AuthZenEnforcerConfig.class);
        AuthZenEnforcerConfig.PolicyConfig values = config.policies().get(policy);
        // Quarkus creates the policies before the startup check runs: a policy without values stops the application
        // here rather than inferring silently
        if (values == null) {
            throw new IllegalStateException(missingValues(policy, "a resource class or method"));
        }
        return new AuthZenHttpSecurityPolicy(PREFIX + policy,
                ExplicitValues.of(policy, values, config.resource().maxIdLength()),
                context.getInjectedReference(Enforcer.class), context.getInjectedReference(UriInfo.class), config);
    }
}
