# Releasing

Releases go to [Maven Central](https://central.sonatype.com) through the Central
Portal API, published by [`.github/workflows/release.yml`](.github/workflows/release.yml).
`0.7.0` is the current release. The authoritative list of published versions is
[maven-metadata.xml](https://repo1.maven.org/maven2/io/github/mbanucu/termux-setup-framework/maven-metadata.xml);
do not rely on a list copied into this file. A version appears on Maven Central
only after its tag's release run succeeds.

The one-time setup is already done for this repository. It is documented below
for reference: it needs an account setup and four repository secrets, none of
which is in the repository.

## One-time setup

### 1. A Central Portal namespace

Sign in at <https://central.sonatype.com> with GitHub and add the namespace
`io.github.mbanucu`, completing the GitHub verification the portal offers. The
`io.github.<user>` form is verified against the GitHub account, which is why the
coordinates are `io.github.mbanucu:termux-setup-framework`.

This namespace is already used by `android-accessible-terminal`; if that
verification is still active, no new namespace is needed. The secrets are still
repository-scoped, so they must be added to this repository even when the same
token and key are reused.

### 2. A publishing token

In the portal, under **Publishing Settings → User Token**, create a token. It has
two parts, a username and a password. Those become
`MAVEN_CENTRAL_USERNAME` and `MAVEN_CENTRAL_PASSWORD`. The account password does
not work for publishing.

### 3. A PGP key

Central requires a detached signature on every file. A dedicated key is better
than a personal one:

```bash
gpg --quick-generate-key "MBanucu <MBanucu@users.noreply.github.com>" rsa4096 sign 2y
keyid=$(gpg --list-secret-keys --with-colons | awk -F: '/^sec:/ {print $5; exit}')
gpg --armor --export "$keyid" > public-key.asc
gpg --armor --export-secret-keys "$keyid" > private-key.asc
```

Upload `public-key.asc` to <https://keys.openpgp.org> and confirm the address.
Central validates signatures against that keyserver; a key that was never
uploaded makes the deployment fail validation with "signature key not found".

```bash
gpg --keyserver keys.openpgp.org --send-keys "$keyid"
```

Keep `private-key.asc` out of the repository and delete it once it is a secret.

### 4. The repository secrets

Add these under **Settings → Secrets and variables → Actions** in
`MBanucu/termux-setup-framework`:

| secret | value |
|---|---|
| `MAVEN_CENTRAL_USERNAME` | the user token's username |
| `MAVEN_CENTRAL_PASSWORD` | the user token's password |
| `SIGNING_KEY` | the contents of `private-key.asc` (armored, whole file) |
| `SIGNING_PASSWORD` | the key's passphrase; leave the secret unset if the key has none |

```bash
gh secret set MAVEN_CENTRAL_USERNAME
gh secret set MAVEN_CENTRAL_PASSWORD
gh secret set SIGNING_KEY < private-key.asc
gh secret set SIGNING_PASSWORD   # only for a passphrase-protected key
```

A GitHub secret cannot hold an empty value, so an unprotected key simply has no
`SIGNING_PASSWORD` secret. `build.gradle.kts` passes an empty passphrase to
`useInMemoryPgpKeys` when the secret is unset. A passphrase-protected key keeps
working: set the secret.

## Publishing a version

Central never allows a version to be replaced, so the version is taken from the
tag. Once the secrets exist and the release commit has passed CI:

```bash
version=0.7.0                       # the version being released
git tag "$version"
git push origin "$version"
gh release create "$version" --title "$version" --notes "One sentence about what changed."
```

Publishing the GitHub release starts the workflow. To retry a failed run without
creating another tag:

```bash
gh workflow run release.yml --ref "$version" -f version="$version"
```

Run it from the tag, not from `main`: the workflow checks out that ref. A
`version` input that disagrees with the tag fails the guard before anything is
uploaded. A dispatch from a branch is refused for the same reason.

The workflow publishes with `publishingType=AUTOMATIC`: the portal validates the
bundle and publishes without another press. If validation fails, nothing is
published and the version stays free: drop the deployment, fix the problem, and
re-run or tag forward.

A successful upload is not a published version. The portal accepts the bundle
immediately, `repo1.maven.org` then takes a while to serve the files — for
`0.6.0` the POM stayed a 404 for about 16 minutes, and `0.7.0` for more than 38.
So the run continues after **Publish**: it polls both files below every 30
seconds for up to 90 minutes and fails, naming the deployment, if they are still
missing. The bound is deliberately longer than any wait seen so far: a red run
here cannot be retried, because the retry would upload the version again and
Central refuses a version it already has.

- <https://repo1.maven.org/maven2/io/github/mbanucu/termux-setup-framework/0.7.0/termux-setup-framework-0.7.0.pom>
- <https://repo1.maven.org/maven2/io/github/mbanucu/termux-setup-framework/maven-metadata.xml>

A green run therefore means a consumer can resolve the version; write the release
notes then. A red run at that step means the artifact really is not downloadable
yet. Check **Deployments** for its state, and once the row reads `PUBLISHED`
check the POM with `curl -I`; no new run is needed, and re-running would upload
the same version again, which the portal rejects.

## Publishing from a workstation

The same task works locally with the secrets in the environment. Check the same
two URLs afterwards with `curl -I`: a `200` on the POM and the version in
`maven-metadata.xml` mean it is published.

```bash
version=0.7.0                       # the version being published
export MAVEN_CENTRAL_USERNAME=…
export MAVEN_CENTRAL_PASSWORD=…
export SIGNING_KEY="$(cat private-key.asc)"
export SIGNING_PASSWORD=…          # omit for a key without a passphrase
./gradlew publishAggregationToCentralPortal -PVERSION_NAME="$version"
```

`nmcpZipAggregation` builds the bundle without uploading it — useful for checking
that the AAR, POM, module metadata, sources, javadoc and signatures are all
present:

```bash
./gradlew nmcpZipAggregation
unzip -l build/nmcp/zip/aggregation.zip
```

## What gets published

`io.github.mbanucu:termux-setup-framework:<version>`, with the AAR, a sources
jar, a javadoc jar, Gradle module metadata, the POM and a `.asc` signature for
each. The POM carries the name, description, GPL-3.0-or-later license, developer
and SCM entries Central requires.

The two apps consume the published AAR at a pinned version; they do not depend
on this repository as a source project.
