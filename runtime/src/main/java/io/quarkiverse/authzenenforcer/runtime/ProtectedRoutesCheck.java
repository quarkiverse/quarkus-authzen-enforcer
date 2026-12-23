package io.quarkiverse.authzenenforcer.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.Properties;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;

import org.jboss.logging.Logger;

import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.PermissionSpec;
import io.quarkus.runtime.StartupEvent;

/**
 * Checks at startup, with the configuration of the running application, the routes bound to the
 * {@value AuthZenHttpSecurityPolicy#NAME} policy, and warns about each route whose requests will be denied without
 * asking the PDP. The requests are still denied; the check only makes the route known before the first request.
 * <p>
 * The build writes the routes to {@value #RESOURCE}: for route {@code i} from 0, {@code route.i.endpoint} (the
 * resource method, as {@code Class#method}), {@code route.i.method} (the HTTP method) and {@code route.i.template}
 * (the template that Quarkus REST reports at request time); for unchecked method {@code i},
 * {@code unchecked.i.endpoint}, a bound method whose template only a request shows, such as a method of a
 * sub-resource.
 */
@Singleton
final class ProtectedRoutesCheck {

    /** The resource that the build writes the routes to. */
    static final String RESOURCE = "META-INF/quarkus-authzen-enforcer-routes.properties";

    private static final Logger LOG = Logger.getLogger(ProtectedRoutesCheck.class);

    void check(@Observes StartupEvent event, Enforcer enforcer) {
        Properties routes = load();
        // Complete messages, not format strings: what a log handler reads is what is written
        for (int i = 0; routes.containsKey("route." + i + ".endpoint"); i++) {
            String route = routes.getProperty("route." + i + ".endpoint") + " (" + routes.getProperty("route." + i
                    + ".method") + " " + routes.getProperty("route." + i + ".template") + ")";
            Optional<String> reason = enforcer.check(routes.getProperty("route." + i + ".method"),
                    routes.getProperty("route." + i + ".template"), PermissionSpec.none());
            if (reason.isPresent()) {
                LOG.warn("Requests to " + route + " will be denied without asking the PDP: " + reason.get());
            } else if (LOG.isDebugEnabled()) {
                LOG.debug("Checked " + route);
            }
        }
        if (LOG.isDebugEnabled()) {
            for (int i = 0; routes.containsKey("unchecked." + i + ".endpoint"); i++) {
                LOG.debug(routes.getProperty("unchecked." + i + ".endpoint") + " is bound to the "
                        + AuthZenHttpSecurityPolicy.NAME + " policy, but its route is only known at request time; it is"
                        + " not checked at startup");
            }
        }
    }

    private static Properties load() {
        Properties routes = new Properties();
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(RESOURCE + " is missing; the build of the application writes it");
            }
            routes.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + RESOURCE, e);
        }
        return routes;
    }
}
