package io.quarkiverse.authzenenforcer.runtime;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import io.github.authzenenforcer.core.enforce.RoleMapping;
import io.github.authzenenforcer.core.enforce.SubjectResolver;
import io.github.authzenenforcer.core.model.Subject;

/**
 * Carries the roles of the caller's {@code SecurityIdentity} along with the claims, from the policy to the subject
 * resolver, for {@code quarkus.authzen-enforcer.subject.roles.*}.
 *
 * <p>
 * The roles travel under {@link #CLAIM} as an instance of this class, which no token and no JSON value can be, so a
 * claim of a token cannot pose as roles. The name has dots, so a dotted claim path of
 * {@code quarkus.authzen-enforcer.subject.properties} cannot reach it either. The resolver gets the claims without it.
 */
final class CallerRoles {

    /** The name under which the roles travel with the claims. */
    static final String CLAIM = "quarkus.authzen-enforcer.granted-roles";

    private final List<String> names;

    private CallerRoles(List<String> names) {
        this.names = names;
    }

    /**
     * Returns the role mapping that the configuration sets.
     *
     * @param subject the subject configuration
     * @return the mapping, or empty if the roles are not mapped
     * @throws IllegalStateException if the configuration is inconsistent
     */
    static Optional<RoleMapping> mapping(AuthZenEnforcerConfig.SubjectConfig subject) {
        Optional<String> property = subject.roles().property();
        Optional<String> prefix = subject.roles().prefix();
        if (property.isEmpty()) {
            if (prefix.isPresent()) {
                throw new IllegalStateException("quarkus.authzen-enforcer.subject.roles.prefix needs"
                        + " quarkus.authzen-enforcer.subject.roles.property, the subject property to write the roles to");
            }
            return Optional.empty();
        }
        Set<String> claimProperties = subject.properties().keySet();
        if (claimProperties.contains(property.get())) {
            throw new IllegalStateException("The subject property " + property.get() + " is set both from a claim, by"
                    + " quarkus.authzen-enforcer.subject.properties, and from the roles, by"
                    + " quarkus.authzen-enforcer.subject.roles.property; choose one");
        }
        RoleMapping.Builder mapping = RoleMapping.toProperty(property.get());
        prefix.ifPresent(mapping::prefix);
        return Optional.of(mapping.build());
    }

    /**
     * Returns a copy of the claims with the caller's roles.
     *
     * @param claims the claims
     * @param roles the roles
     * @return the claims with the roles
     */
    static Map<String, Object> attach(Map<String, Object> claims, Collection<String> roles) {
        Map<String, Object> copy = new LinkedHashMap<>(claims);
        copy.put(CLAIM, new CallerRoles(List.copyOf(roles)));
        return copy;
    }

    /**
     * Returns a resolver that resolves the subject from the claims without the roles, then writes the roles into it.
     *
     * @param delegate the resolver of the claims
     * @param mapping the role mapping
     * @return the resolver
     */
    static SubjectResolver resolver(SubjectResolver delegate, RoleMapping mapping) {
        return new MappingResolver(Objects.requireNonNull(delegate, "delegate must not be null"),
                Objects.requireNonNull(mapping, "mapping must not be null"));
    }

    private static Map<String, Object> detach(Map<String, Object> claims) {
        if (!claims.containsKey(CLAIM)) {
            return claims;
        }
        Map<String, Object> copy = new LinkedHashMap<>(claims);
        copy.remove(CLAIM);
        return copy;
    }

    private static List<String> of(Map<String, Object> claims) {
        return claims.get(CLAIM) instanceof CallerRoles roles ? roles.names : List.of();
    }

    @Override
    public String toString() {
        // Keep the names out of logs of the claims
        return "CallerRoles[" + names.size() + "]";
    }

    private record MappingResolver(SubjectResolver delegate, RoleMapping mapping) implements SubjectResolver {

        @Override
        public Subject resolve(Map<String, Object> claims) {
            return mapping.apply(delegate.resolve(detach(claims)), of(claims));
        }
    }
}
