package io.quarkiverse.authzenenforcer.it;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the container images of the PDPs from {@code compose.yaml}, the only place that names their versions, so that
 * Dependabot can update them.
 */
final class ComposeImages {

    private static final String COMPOSE_FILE = "compose.yaml";
    private static final Pattern IMAGE_LINE = Pattern.compile("^\\s*image:\\s*(\\S+)\\s*$");

    private ComposeImages() {
    }

    /** Returns the image, with its tag, of the one service in {@code compose.yaml} from the repository. */
    static String of(String repository) {
        String found = null;
        try (InputStream in = ComposeImages.class.getClassLoader().getResourceAsStream(COMPOSE_FILE)) {
            if (in == null) {
                throw new IllegalStateException(COMPOSE_FILE + " is not on the test classpath");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                Matcher matcher = IMAGE_LINE.matcher(line);
                if (matcher.matches() && matcher.group(1).startsWith(repository + ":")) {
                    if (found != null) {
                        throw new IllegalStateException(COMPOSE_FILE + " names " + repository + " more than once");
                    }
                    found = matcher.group(1);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (found == null) {
            throw new IllegalStateException(COMPOSE_FILE + " has no image of " + repository);
        }
        return found;
    }
}
