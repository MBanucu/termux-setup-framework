# Releasing

Releases go to [Maven Central](https://central.sonatype.com) through the Central
Portal API, published by [`.github/workflows/release.yml`](.github/workflows/release.yml).
The workflow has published `0.1.0`, `0.2.0`, `0.2.1`, `0.3.0` and `0.3.1`;
`0.3.2` is the current release. A version appears on Maven Central only after its
tag's release run succeeds.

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
git tag 0.3.2
git push origin 0.3.2
gh release create 0.3.2 --title "0.3.2" --notes "Diagnostics in an AAT dialog, result output at the live grid width, and android-accessible-terminal 0.3.3."
```

Publishing the GitHub release starts the workflow. To retry a failed run without
creating another tag:

```bash
gh workflow run release.yml --ref 0.3.2 -f version=0.3.2
```

Run it from the tag, not from `main`: the workflow checks out that ref. A
`version` input that disagrees with the tag fails the guard before anything is
uploaded. A dispatch from a branch is refused for the same reason.

The workflow publishes with `publishingType=AUTOMATIC`: the portal validates the
bundle and publishes without another press. Watch **Deployments** until the row
reads `PUBLISHED`; validation takes a few minutes and the repository mirrors it
shortly after. If validation fails, nothing is published and the version stays
free: drop the deployment, fix the problem, and re-run or tag forward.

## Publishing from a workstation

The same task works locally with the secrets in the environment:

```bash
export MAVEN_CENTRAL_USERNAME=…
export MAVEN_CENTRAL_PASSWORD=…
export SIGNING_KEY="$(cat private-key.asc)"
export SIGNING_PASSWORD=…          # omit for a key without a passphrase
./gradlew publishAggregationToCentralPortal -PVERSION_NAME=0.3.2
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
