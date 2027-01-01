<p align="center"><img src="docs/modules/ROOT/assets/images/quarkus-authzen-enforcer.svg" alt="" width="128"></p>

<h1 align="center">Quarkus AuthZEN Enforcer</h1>

<p align="center">
<a href="https://central.sonatype.com/artifact/io.quarkiverse.authzenenforcer/quarkus-authzen-enforcer"><img src="https://img.shields.io/maven-central/v/io.quarkiverse.authzenenforcer/quarkus-authzen-enforcer?logo=apache-maven" alt="Maven Central"></a>
<a href="https://github.com/quarkiverse/quarkus-authzen-enforcer/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/quarkiverse/quarkus-authzen-enforcer/build.yml?branch=main&amp;label=build" alt="Build"></a>
<a href="https://docs.quarkiverse.io/quarkus-authzen-enforcer/dev/"><img src="https://img.shields.io/badge/docs-docs.quarkiverse.io-blue" alt="Documentation"></a>
<a href="LICENSE"><img src="https://img.shields.io/github/license/quarkiverse/quarkus-authzen-enforcer" alt="License"></a>
</p>

A Quarkus extension that makes your application a **Policy Enforcement Point (PEP)** for the
[OpenID AuthZEN Authorization API](https://openid.net/specs/authorization-api-1_0-final.html).
Before a Jakarta REST resource method runs, it asks a Policy Decision Point (PDP) whether the caller
may perform the request, and lets the request through only when the PDP permits it.

It is built on [authzen-enforcer](https://github.com/authzenenforcer/authzen-enforcer), a Java
AuthZEN client with no runtime dependencies, and plugs into Quarkus Security as an HTTP security
policy. Optionally, the PDP also answers the permission checks of `@PermissionsAllowed`.

> **Status:** experimental. Configuration and behavior may change with the feedback of its users; a
> breaking change of the configuration will come with a deprecation first once the extension is in
> preview.
>
> This is an independent project. It is not affiliated with or endorsed by the OpenID Foundation.

## Example

```properties
quarkus.authzen-enforcer.pdp.url=https://pdp.example.com
```

```java
@Path("/documents")
@AuthorizationPolicy(name = "authzen")
public class DocumentResource {

    @GET
    @Path("/{id}")
    public Document read(@PathParam("id") String id) {
        // reached only when the PDP permits:
        // subject {type: "user", id: <sub>}, action {name: "read"}, resource {type: "documents", id: <id>}
    }
}
```

The action comes from the HTTP method, and the resource from the matched route template, never from
the raw request URI. When no decision can be obtained, the request is denied.

## Documentation

The [documentation](https://docs.quarkiverse.io/quarkus-authzen-enforcer/dev/) covers the
installation, the configuration and the migration from `quarkus-keycloak-authorization`. Its source is
in [`docs/`](docs/modules/ROOT/pages/index.adoc).

## Building

```bash
mvn clean install
```

Java 21 and Quarkus 4.x are required.

The integration tests run against Keycloak, Cerbos and Open Policy Agent (OPA) as AuthZEN PDPs, which Testcontainers starts.
They need a container runtime that Testcontainers supports, such as Docker or Podman; see
[Supported container runtimes](https://java.testcontainers.org/supported_docker_environment/). Without one, build the
extension and run its own tests only:

```bash
mvn clean install -pl runtime,runtime-dev,deployment
```

## License

[Apache License 2.0](LICENSE)
