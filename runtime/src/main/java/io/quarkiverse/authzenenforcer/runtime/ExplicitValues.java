package io.quarkiverse.authzenenforcer.runtime;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.authzenenforcer.core.enforce.PermissionSpec;

/**
 * The explicit values of a policy {@code authzen:<name>}, from {@code quarkus.authzen-enforcer.policies.<name>.*}.
 * <p>
 * A value that is exactly a name in braces, such as {@code {id}}, is the value of that path parameter in the request:
 * a value at the place in the path that the route chose. Any other value is taken literally. Every path parameter of
 * the request is checked as the inference checks an id, whether a value uses it or not: the inference does not check
 * them on a route that it cannot infer from, where an explicit type and id replace the whole resource.
 */
final class ExplicitValues {

    private static final Pattern VARIABLE = Pattern.compile("\\{([^{}\\s]+)}");

    private final String policy;
    private final int maxIdLength;
    private final Optional<String> action;
    private final Optional<String> resourceType;
    private final Optional<String> resourceId;
    private final Map<String, String> resourceProperties;
    private final Map<String, String> context;

    private ExplicitValues(String policy, AuthZenEnforcerConfig.PolicyConfig config, int maxIdLength) {
        this.policy = policy;
        this.maxIdLength = maxIdLength;
        this.action = checked("action", config.action());
        this.resourceType = checked("resource-type", config.resourceType());
        this.resourceId = checked("resource-id", config.resourceId());
        this.resourceProperties = checked("resource-properties", config.resourceProperties());
        this.context = checked("context", config.context());
    }

    /**
     * Reads the explicit values of a policy.
     *
     * @param policy the name after {@code authzen:}
     * @param config the configuration of the policy
     * @param maxIdLength the longest path parameter accepted
     * @return the values
     * @throws IllegalStateException if a value is blank or starts or ends with whitespace
     */
    static ExplicitValues of(String policy, AuthZenEnforcerConfig.PolicyConfig config, int maxIdLength) {
        return new ExplicitValues(policy, config, maxIdLength);
    }

    /**
     * Returns the path parameters that the values use.
     *
     * @return the names, sorted
     */
    Set<String> variables() {
        Set<String> names = new TreeSet<>();
        Consumer<String> collect = value -> variable(value).ifPresent(names::add);
        action.ifPresent(collect);
        resourceType.ifPresent(collect);
        resourceId.ifPresent(collect);
        resourceProperties.values().forEach(collect);
        context.values().forEach(collect);
        return names;
    }

    /**
     * Returns the values for a check of a route at startup, where only their presence counts.
     *
     * @return the values, with the names of path parameters in place of their values
     */
    PermissionSpec forCheck() {
        return build(value -> value);
    }

    /**
     * Returns the values for a request.
     *
     * @param variables the path parameters of the request
     * @return the values
     * @throws IllegalArgumentException if a path parameter is empty, longer than the limit or contains a control
     *         character: the input of the caller
     * @throws IllegalStateException if a value uses a path parameter that the request does not have
     */
    PermissionSpec resolve(Map<String, String> variables) {
        variables.forEach(this::checkVariable);
        return build(value -> {
            Optional<String> name = variable(value);
            if (name.isEmpty()) {
                return value;
            }
            String resolved = variables.get(name.get());
            if (resolved == null) {
                throw new IllegalStateException("the policy authzen:" + policy + " uses the path parameter "
                        + name.get() + ", which the route does not have");
            }
            return resolved;
        });
    }

    private PermissionSpec build(UnaryOperator<String> value) {
        PermissionSpec.Builder spec = PermissionSpec.builder();
        action.map(value).ifPresent(spec::action);
        resourceType.map(value).ifPresent(spec::resourceType);
        resourceId.map(value).ifPresent(spec::resourceId);
        resourceProperties.forEach((name, v) -> spec.resourceProperty(name, value.apply(v)));
        context.forEach((name, v) -> spec.context(name, value.apply(v)));
        return spec.build();
    }

    // The name only: the value is the caller's input, which must not reach the log
    private void checkVariable(String name, String value) {
        if (value.isEmpty()) {
            throw new IllegalArgumentException("path parameter " + name + " is empty");
        }
        if (value.length() > maxIdLength) {
            throw new IllegalArgumentException("path parameter " + name + " is longer than " + maxIdLength
                    + " characters");
        }
        if (value.codePoints().anyMatch(c -> Character.getType(c) == Character.CONTROL)) {
            throw new IllegalArgumentException("path parameter " + name + " contains a control character");
        }
    }

    /**
     * Tells whether a value is a path parameter in braces, and so chosen by the caller.
     *
     * @param value the value
     * @return {@code true} for a value such as {@code {id}}
     */
    static boolean isVariable(String value) {
        return variable(value).isPresent();
    }

    private static Optional<String> variable(String value) {
        Matcher matcher = VARIABLE.matcher(value);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private Optional<String> checked(String key, Optional<String> value) {
        value.ifPresent(v -> check(key, v));
        return value;
    }

    private Map<String, String> checked(String key, Map<String, String> values) {
        Map<String, String> copy = new LinkedHashMap<>();
        BiConsumer<String, String> add = (name, v) -> {
            check(key + ".\"" + name + "\"", v);
            copy.put(name, v);
        };
        values.forEach(add);
        return copy;
    }

    // An empty or padded value would ask the PDP about something else than what the configuration seems to say
    private void check(String key, String value) {
        if (value.isBlank() || !value.strip().equals(value)) {
            throw new IllegalStateException("quarkus.authzen-enforcer.policies." + policy + "." + key
                    + " must not be blank or start or end with whitespace");
        }
    }
}
