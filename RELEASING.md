# Releasing

Pushing a `v<version>` tag publishes `com.usediver:push` to Maven Central
through [`publish.yml`](.github/workflows/publish.yml). The tag must match
`version` in `build.gradle.kts`, or the workflow stops before publishing.

```sh
# bump version in build.gradle.kts and add a CHANGELOG entry, commit, then:
git tag v0.1.0
git push origin v0.1.0
```

A version on Maven Central can never be replaced or removed.

## One-time setup

1. **Namespace.** On https://central.sonatype.com, add the namespace
   `com.usediver`. The portal gives you a TXT record to add to the DNS of
   `usediver.com`. Once it resolves, the namespace is verified. The builders in
   `usediver/diver-builders` publish under the same namespace.
2. **Portal token.** Under Account, generate a user token, and add its two
   halves as the repository secrets `MAVEN_CENTRAL_USERNAME` and
   `MAVEN_CENTRAL_PASSWORD`.
3. **Signing key.** Every artifact must be GPG-signed:

   ```sh
   gpg --full-generate-key
   gpg --list-secret-keys --keyid-format=long
   gpg --keyserver keyserver.ubuntu.com --send-keys <KEY_ID>
   gpg --export-secret-keys --armor <KEY_ID> > signing-key.asc
   ```

   Add the contents of `signing-key.asc` as `SIGNING_KEY` and its passphrase as
   `SIGNING_KEY_PASSWORD`, then delete the file.

To check the artifacts locally without publishing, run
`./gradlew publishToMavenLocal`. Without a signing key it skips signing.
