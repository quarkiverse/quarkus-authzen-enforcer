package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.http.TestHTTPResource;

/**
 * Sends request targets byte for byte, without a client that normalizes them, and checks that whenever a resource
 * method runs, the PDP was asked exactly once, about the action of that method and the id that it received.
 * Run it on every Quarkus upgrade: it guards the rule that the decision follows the route that Quarkus matched.
 */
class PathNormalizationTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)));

    private static final Pattern HANDLER = Pattern.compile("^(read|delete|cancel) (.*)$");
    private static final Pattern PDP_ID = Pattern.compile("\"resource\":\\{\"type\":\"([^\"]*)\",\"id\":\"([^\"]*)\"");
    private static final Pattern PDP_ACTION = Pattern.compile("\"action\":\\{\"name\":\"([^\"]*)\"");

    @TestHTTPResource("/")
    URL base;

    @Test
    void theDecisionMatchesTheResourceMethodThatRuns() throws IOException {
        String[][] targets = {
                { "GET", "/documents/42" },
                { "GET", "//documents/42" },
                { "GET", "/documents//42" },
                { "GET", "/documents/./42" },
                { "GET", "/documents/../documents/42" },
                { "GET", "/x/../documents/42" },
                { "GET", "/documents/%2E%2E/documents/42" },
                { "GET", "/documents/%2e/42" },
                { "GET", "/documents/42;x=1" },
                { "GET", "/documents;x=1/42" },
                { "GET", "/documents/4%2F2" },
                { "GET", "/documents/42/" },
                { "GET", "/DOCUMENTS/42" },
                { "GET", "/documents/%34%32" },
                { "GET", "/documents/a%3Bb" },
                { "GET", "/documents/42%00" },
                { "GET", "/documents/42?id=7" },
                { "GET", "/documents/42#frag" },
                { "GET", "/documents/%2e%2e" },
                { "DELETE", "/documents/42/../denied" },
                { "DELETE", "/documents/denied/." },
                { "DELETE", "/documents/denied%2F..%2F42" },
                { "POST", "/documents/42/./cancel" },
                { "POST", "/documents/42/cancel/../cancel" },
        };
        List<String> problems = new ArrayList<>();
        for (String[] target : targets) {
            FakePdp.clear();
            String[] response = send(target[0], target[1]);
            int status = Integer.parseInt(response[0]);
            String body = response[1];
            List<String> pdp = FakePdp.bodies();
            String line = target[0] + " " + target[1] + " -> " + status + " " + body + " PDP " + pdp;
            Matcher handler = HANDLER.matcher(body);
            if (status == 200 && handler.matches()) {
                if (pdp.size() != 1) {
                    problems.add(line + ": the method ran after " + pdp.size() + " PDP requests");
                    continue;
                }
                Matcher id = PDP_ID.matcher(pdp.get(0));
                Matcher action = PDP_ACTION.matcher(pdp.get(0));
                if (!id.find() || !action.find() || !id.group(2).equals(handler.group(2))
                        || !action.group(1).equals(handler.group(1))) {
                    problems.add(line + ": the method got " + handler.group(1) + " " + handler.group(2));
                }
            } else if (status == 200) {
                problems.add(line + ": unexpected 200 body");
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    private String[] send(String method, String target) throws IOException {
        try (Socket socket = new Socket(base.getHost(), base.getPort())) {
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            out.write((method + " " + target + " HTTP/1.1\r\nHost: localhost\r\nAuthorization: " + TestApp.ALICE
                    + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            InputStream in = socket.getInputStream();
            String raw = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            String status = raw.substring(9, 12);
            int split = raw.indexOf("\r\n\r\n");
            String body = split < 0 ? "" : raw.substring(split + 4);
            if (raw.toLowerCase().contains("transfer-encoding: chunked")) {
                body = dechunk(body);
            }
            return new String[] { status, body.trim() };
        }
    }

    private static String dechunk(String body) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < body.length()) {
            int eol = body.indexOf("\r\n", i);
            if (eol < 0) {
                break;
            }
            int size = Integer.parseInt(body.substring(i, eol).trim(), 16);
            if (size == 0) {
                break;
            }
            out.append(body, eol + 2, eol + 2 + size);
            i = eol + 2 + size + 2;
        }
        return out.toString();
    }
}
